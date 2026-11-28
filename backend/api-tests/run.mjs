// FitSphere — API integration tests (Node.js 18+, no dependencies).
//
// Exercises every endpoint of docs/API_CONTRACT.md against a running backend:
// authentication, the authorization matrix, validation, the 3-in-1 member
// creation and its rollback, renewals, soft deletes, and the booking
// transaction under concurrent requests (TEST-01 .. TEST-05 in docs/TASKS.md).
//
// Usage (needs a FRESHLY SEEDED database: schema.sql then seed.sql):
//   node backend/api-tests/run.mjs
//   API_URL=http://localhost:8080/fitsphere/api node backend/api-tests/run.mjs
//
// The run modifies data (creates members, classes, bookings). Reset the
// database before running it again.

const API = (process.env.API_URL || "http://localhost:8080/fitsphere/api").replace(/\/$/, "");
const GYM_TZ = process.env.APP_TIMEZONE || "Africa/Tunis";

let passed = 0;
let failed = 0;
const failures = [];

function check(name, cond, extra) {
  if (cond) {
    passed++;
  } else {
    failed++;
    failures.push(name + (extra !== undefined ? ` — ${JSON.stringify(extra).slice(0, 300)}` : ""));
    console.log(`  ✗ ${name}`);
  }
}

class Actor {
  constructor(name) {
    this.name = name;
    this.cookie = "";
  }
  async call(method, path, body, extraHeaders = {}) {
    const headers = { Accept: "application/json", ...extraHeaders };
    if (this.cookie) headers.Cookie = this.cookie;
    if (body !== undefined) headers["Content-Type"] = "application/json; charset=UTF-8";
    const res = await fetch(API + path, { method, headers, body: body === undefined ? undefined : JSON.stringify(body) });
    for (const c of res.headers.getSetCookie?.() || []) {
      if (c.startsWith("JSESSIONID=")) {
        const value = c.split(";")[0];
        this.cookie = /Max-Age=0/i.test(c) || value === "JSESSIONID=" ? "" : value;
      }
    }
    const text = await res.text();
    let data = null;
    try {
      data = text ? JSON.parse(text) : null;
    } catch {
      data = text;
    }
    return { status: res.status, data, text, headers: res.headers };
  }
  get(p) { return this.call("GET", p); }
  post(p, b) { return this.call("POST", p, b ?? {}); }
  put(p, b) { return this.call("PUT", p, b ?? {}); }
  del(p) { return this.call("DELETE", p); }
  async login(email, password) {
    const r = await this.post("/auth/login", { email, password });
    if (r.status !== 200) throw new Error(`${this.name} login failed: ${r.text}`);
    return r.data.user;
  }
}

const section = (t) => console.log(`\n${t}`);
const isErr = (r, status, code) => r.status === status && r.data && r.data.error === code && typeof r.data.message === "string";

function todayAtGym() {
  const parts = Object.fromEntries(
    new Intl.DateTimeFormat("en-CA", { timeZone: GYM_TZ, year: "numeric", month: "2-digit", day: "2-digit" })
      .formatToParts(new Date()).map((p) => [p.type, p.value])
  );
  return `${parts.year}-${parts.month}-${parts.day}`;
}
function addDays(iso, n) {
  const d = new Date(iso + "T00:00:00Z");
  d.setUTCDate(d.getUTCDate() + n);
  return d.toISOString().slice(0, 10);
}
/** startDate.plusMonths(n).minusDays(1) with end-of-month clamping, like java.time. */
function inclusiveEnd(iso, months) {
  const [y, m, d] = iso.split("-").map(Number);
  const total = y * 12 + (m - 1) + months;
  const ny = Math.floor(total / 12), nm = (total % 12) + 1;
  const last = new Date(Date.UTC(ny, nm, 0)).getUTCDate();
  const end = new Date(Date.UTC(ny, nm - 1, Math.min(d, last)));
  end.setUTCDate(end.getUTCDate() - 1);
  return end.toISOString().slice(0, 10);
}

const TODAY = todayAtGym();
const visitor = new Actor("visitor");
const admin = new Actor("admin");
const amira = new Actor("amira");
const youssef = new Actor("youssef");
const salma = new Actor("salma");

// ---------------------------------------------------------------------------
section("Authentication");
{
  let r = await visitor.post("/auth/login", { email: "admin@fitsphere.com" });
  check("login without password -> 400 VALIDATION_ERROR", isErr(r, 400, "VALIDATION_ERROR"), r.data);
  r = await visitor.post("/auth/login", { email: "admin@fitsphere.com", password: "nope" });
  check("wrong password -> 401 INVALID_CREDENTIALS", isErr(r, 401, "INVALID_CREDENTIALS"), r.data);
  r = await visitor.post("/auth/login", { email: "ghost@fitsphere.com", password: "Member123!" });
  check("unknown email -> 401 INVALID_CREDENTIALS", isErr(r, 401, "INVALID_CREDENTIALS"), r.data);
  r = await visitor.post("/auth/login", { email: "karim@fitsphere.com", password: "Member123!" });
  check("inactive account -> 401 INVALID_CREDENTIALS", isErr(r, 401, "INVALID_CREDENTIALS"), r.data);
  r = await visitor.call("POST", "/auth/login", undefined, { "Content-Type": "application/json" });
  check("login with empty body -> 400", isErr(r, 400, "VALIDATION_ERROR"), r.data);
  r = await visitor.get("/auth/me");
  check("visitor GET /auth/me -> 401 AUTHENTICATION_REQUIRED", isErr(r, 401, "AUTHENTICATION_REQUIRED"), r.data);

  r = await admin.post("/auth/login", { email: "Admin@FitSphere.com", password: "Admin123!" });
  check("admin login 200 with message + 6-field user", r.status === 200 && r.data.message === "Login successful"
    && JSON.stringify(Object.keys(r.data.user)) === JSON.stringify(["id", "fullName", "email", "phone", "role", "accountStatus"])
    && r.data.user.role === "ADMIN", r.data);
  check("response is JSON UTF-8", /application\/json;\s*charset=UTF-8/i.test(r.headers.get("content-type") || ""), r.headers.get("content-type"));
  check("session cookie JSESSIONID issued", admin.cookie.startsWith("JSESSIONID="), admin.cookie);
  r = await admin.get("/auth/me");
  check("admin GET /auth/me 200", r.status === 200 && r.data.email === "admin@fitsphere.com" && !("password" in r.data), r.data);

  await amira.login("amira@fitsphere.com", "Member123!");
  await youssef.login("youssef@fitsphere.com", "Member123!");
  await salma.login("salma@fitsphere.com", "Member123!");
}

// ---------------------------------------------------------------------------
section("Authorization matrix & CORS");
{
  let r = await amira.get("/users");
  check("member GET /users -> 403 ACCESS_DENIED", isErr(r, 403, "ACCESS_DENIED"), r.data);
  r = await visitor.get("/users");
  check("visitor GET /users -> 401", isErr(r, 401, "AUTHENTICATION_REQUIRED"), r.data);
  r = await admin.get("/users/me");
  check("admin GET /users/me -> 403", isErr(r, 403, "ACCESS_DENIED"), r.data);
  r = await admin.put("/users/me/password", { currentPassword: "Admin123!", newPassword: "Admin456!" });
  check("admin PUT /users/me/password -> 403 (member only)", isErr(r, 403, "ACCESS_DENIED"), r.data);
  r = await visitor.post("/bookings", { classId: 1 });
  check("visitor POST /bookings -> 401", isErr(r, 401, "AUTHENTICATION_REQUIRED"), r.data);
  r = await admin.post("/bookings", { classId: 1 });
  check("admin POST /bookings -> 403", isErr(r, 403, "ACCESS_DENIED"), r.data);
  r = await admin.get("/bookings/my");
  check("admin GET /bookings/my -> 403", isErr(r, 403, "ACCESS_DENIED"), r.data);
  r = await admin.get("/subscriptions/my");
  check("admin GET /subscriptions/my -> 403", isErr(r, 403, "ACCESS_DENIED"), r.data);
  r = await amira.get("/payments");
  check("member GET /payments -> 403", isErr(r, 403, "ACCESS_DENIED"), r.data);
  r = await amira.get("/subscriptions");
  check("member GET /subscriptions -> 403", isErr(r, 403, "ACCESS_DENIED"), r.data);
  r = await amira.get("/bookings");
  check("member GET /bookings -> 403", isErr(r, 403, "ACCESS_DENIED"), r.data);
  r = await amira.post("/trainers", { fullName: "X", specialization: "Y" });
  check("member POST /trainers -> 403", isErr(r, 403, "ACCESS_DENIED"), r.data);
  r = await visitor.post("/classes", {});
  check("visitor POST /classes -> 401", isErr(r, 401, "AUTHENTICATION_REQUIRED"), r.data);
  r = await visitor.get("/nope");
  check("unknown resource -> 404 RESOURCE_NOT_FOUND (JSON)", isErr(r, 404, "RESOURCE_NOT_FOUND"), r.data);
  r = await admin.post("/payments", { amount: 1 });
  check("no standalone POST /payments -> 404", isErr(r, 404, "RESOURCE_NOT_FOUND"), r.data);

  r = await visitor.call("OPTIONS", "/users", undefined, { Origin: "http://localhost:3000", "Access-Control-Request-Method": "POST" });
  check("preflight: 200, empty body, CORS headers with credentials", r.status === 200 && r.text === ""
    && r.headers.get("access-control-allow-origin") === "http://localhost:3000"
    && r.headers.get("access-control-allow-credentials") === "true"
    && /PUT/.test(r.headers.get("access-control-allow-methods") || ""), [...r.headers.entries()]);
  r = await visitor.call("GET", "/plans", undefined, { Origin: "https://evil.example" });
  check("unknown origin gets no CORS header", r.status === 200 && r.headers.get("access-control-allow-origin") === null, r.headers.get("access-control-allow-origin"));
}

// ---------------------------------------------------------------------------
section("Public catalog");
let publicClasses, plans, trainers;
{
  let r = await visitor.get("/trainers");
  trainers = r.data;
  check("public trainers = 4 active with contract keys", r.status === 200 && r.data.length === 4 && r.data.every((t) => t.isActive === true)
    && JSON.stringify(Object.keys(r.data[0])) === JSON.stringify(["id", "fullName", "specialization", "phone", "email", "isActive"]), r.data?.[0]);
  r = await admin.get("/trainers?all=true");
  check("admin trainers?all=true = 5", r.data.length === 5, r.data?.length);
  const inactiveTrainer = r.data.find((t) => !t.isActive);
  r = await visitor.get("/trainers?all=true");
  check("visitor: all=true is ignored", r.data.length === 4, r.data?.length);
  r = await amira.get("/trainers?all=true");
  check("member: all=true is ignored", r.data.length === 4, r.data?.length);
  r = await visitor.get(`/trainers/${trainers[0].id}`);
  check("trainer details", r.status === 200 && r.data.id === trainers[0].id, r.data);
  r = await visitor.get(`/trainers/${inactiveTrainer.id}`);
  check("inactive trainer hidden from public -> 404", isErr(r, 404, "RESOURCE_NOT_FOUND"), r.data);
  r = await visitor.get("/trainers/abc");
  check("non-numeric id -> 404", isErr(r, 404, "RESOURCE_NOT_FOUND"), r.data);

  r = await visitor.get("/plans");
  plans = r.data;
  check("public plans = 3 active with contract keys", r.data.length === 3
    && JSON.stringify(Object.keys(r.data[0])) === JSON.stringify(["id", "name", "durationMonths", "price", "description", "isActive"]), r.data?.[0]);
  check("prices serialized with two decimals", /"price":80\.00/.test(r.text), r.text.slice(0, 120));
  check("API responses are not cacheable", /no-store/.test(r.headers.get("cache-control") || ""), r.headers.get("cache-control"));
  r = await visitor.get(`/plans/${plans[0].id}`);
  check("plan details", r.status === 200 && r.data.name === plans[0].name, r.data);
  r = await admin.get("/plans?all=true");
  check("admin plans?all=true = 4", r.data.length === 4, r.data?.length);

  r = await visitor.get("/classes");
  publicClasses = r.data;
  check("public classes: SCHEDULED + future only, contract keys, computed fields", r.status === 200 && r.data.length === 11
    && r.data.every((c) => c.status === "SCHEDULED" && c.isBookable === true && typeof c.activeBookingsCount === "number" && c.trainerName)
    && JSON.stringify(Object.keys(r.data[0])) === JSON.stringify(["id", "name", "description", "trainerId", "trainerName", "classDate", "startTime", "endTime", "capacity", "activeBookingsCount", "status", "isBookable"]), r.data?.[0]);
  check("date and time formats", /^\d{4}-\d\d-\d\d$/.test(r.data[0].classDate) && /^\d\d:\d\d:\d\d$/.test(r.data[0].startTime), r.data?.[0]);
  check("classes ordered by date and start time", r.data.every((c, i) => i === 0 || (r.data[i - 1].classDate + r.data[i - 1].startTime) <= (c.classDate + c.startTime)));
  r = await visitor.get("/classes?status=ALL&includePast=true");
  check("visitor: status=ALL / includePast are ignored", r.status === 200 && r.data.length === 11, r.data?.length);
  r = await visitor.get(`/classes/${publicClasses[0].id}`);
  check("class details", r.status === 200 && r.data.id === publicClasses[0].id && r.data.isBookable === true, r.data);
  r = await admin.get("/classes?status=ALL&includePast=true");
  check("admin sees all 14 seeded classes", r.data.length === 14, r.data?.length);
  r = await admin.get("/classes?status=CANCELLED");
  check("admin status filter", r.data.length === 1 && r.data[0].status === "CANCELLED" && r.data[0].isBookable === false, r.data);
  r = await admin.get("/classes?status=BOGUS");
  check("admin invalid status -> 400", isErr(r, 400, "VALIDATION_ERROR"), r.data);
}

// ---------------------------------------------------------------------------
section("Trainer administration");
{
  let r = await admin.post("/trainers", { fullName: "Sarah Connor", specialization: "Pilates & Core", phone: "22334455", email: "sarah@example.com" });
  check("create trainer 201", r.status === 201 && r.data.message && r.data.trainer.isActive === true && r.data.trainer.email === "sarah@example.com", r.data);
  const id = r.data.trainer.id;
  r = await admin.post("/trainers", { fullName: "Dup", specialization: "X", email: "Sarah@Example.com" });
  check("duplicate trainer email -> 409 EMAIL_ALREADY_EXISTS", isErr(r, 409, "EMAIL_ALREADY_EXISTS"), r.data);
  r = await admin.post("/trainers", { specialization: "X" });
  check("missing fullName -> 400", isErr(r, 400, "VALIDATION_ERROR"), r.data);
  r = await admin.put(`/trainers/${id}`, { fullName: "Sarah Connor", specialization: "Pilates (Lead)", phone: "", email: "sarah@example.com" });
  check("update trainer (empty phone becomes null)", r.status === 200 && r.data.trainer.specialization === "Pilates (Lead)" && r.data.trainer.phone === null, r.data);
  r = await admin.del(`/trainers/${id}`);
  check("DELETE trainer = soft delete", r.status === 200 && r.data.id === id && r.data.isActive === false, r.data);
  r = await admin.get("/trainers?all=true");
  check("soft-deleted trainer still exists", r.data.some((t) => t.id === id && t.isActive === false));
  r = await admin.put(`/trainers/${id}/status`, { isActive: true });
  check("reactivate trainer", r.status === 200 && r.data.isActive === true, r.data);
  r = await admin.put(`/trainers/${id}/status`, { isActive: "maybe" });
  check("invalid isActive -> 400", isErr(r, 400, "VALIDATION_ERROR"), r.data);
  r = await admin.put(`/trainers/999999`, { fullName: "x", specialization: "y" });
  check("update unknown trainer -> 404", isErr(r, 404, "RESOURCE_NOT_FOUND"), r.data);
}

// ---------------------------------------------------------------------------
section("Plan administration");
let inactivePlanId;
{
  let r = await admin.post("/plans", { name: "Annual", durationMonths: 12, price: 700, description: "A full year." });
  check("create plan 201", r.status === 201 && r.data.plan.price === 700 && r.data.plan.isActive === true, r.data);
  inactivePlanId = r.data.plan.id;
  r = await admin.post("/plans", { name: "Annual", durationMonths: 12, price: 700 });
  check("duplicate plan name -> 400 VALIDATION_ERROR", isErr(r, 400, "VALIDATION_ERROR"), r.data);
  r = await admin.post("/plans", { name: "Bad", durationMonths: 0, price: 10 });
  check("duration 0 -> 400", isErr(r, 400, "VALIDATION_ERROR"), r.data);
  r = await admin.post("/plans", { name: "Bad", durationMonths: 1, price: -1 });
  check("negative price -> 400", isErr(r, 400, "VALIDATION_ERROR"), r.data);
  r = await admin.put(`/plans/${inactivePlanId}`, { name: "Annual Pro", durationMonths: 12, price: 750.5, description: "Updated" });
  check("update plan", r.status === 200 && r.data.plan.name === "Annual Pro" && r.data.plan.price === 750.5, r.data);
  r = await admin.put(`/plans/${inactivePlanId}/status`, { isActive: false });
  check("deactivate plan", r.status === 200 && r.data.isActive === false, r.data);
  r = await visitor.get("/plans");
  check("inactive plan hidden from public list", !r.data.some((p) => p.id === inactivePlanId));
  r = await visitor.get(`/plans/${inactivePlanId}`);
  check("inactive plan hidden from public details", r.status === 404, r.data);
  r = await admin.del(`/plans/${inactivePlanId}`);
  check("DELETE plan = soft delete", r.status === 200 && r.data.isActive === false, r.data);
}

// ---------------------------------------------------------------------------
section("Unified member creation (3-in-1)");
const newMember = new Actor("newMember");
let created;
{
  const quarterly = plans.find((p) => p.durationMonths === 3);
  const base = { fullName: "Ahmed Ali", email: "ahmed@example.com", phone: "12345678", password: "initialPassword123",
    planId: quarterly.id, startDate: "2026-11-26", amount: 210.0, paymentDate: "2026-11-26" };
  const before = (await admin.get("/users?role=ALL")).data.length;
  const subsBefore = (await admin.get("/subscriptions")).data.length;
  const paysBefore = (await admin.get("/payments")).data.length;

  for (const key of Object.keys(base)) {
    const body = { ...base };
    delete body[key];
    const r = await admin.post("/users", body);
    check(`missing ${key} -> 400 VALIDATION_ERROR`, isErr(r, 400, "VALIDATION_ERROR"), r.data);
  }
  let r = await admin.post("/users", { ...base, password: "short" });
  check("password shorter than 6 -> 400", isErr(r, 400, "VALIDATION_ERROR"), r.data);
  r = await admin.post("/users", { ...base, password: "has space1" });
  check("password with whitespace -> 400", isErr(r, 400, "VALIDATION_ERROR"), r.data);
  r = await admin.post("/users", { ...base, amount: -5 });
  check("negative amount -> 400", isErr(r, 400, "VALIDATION_ERROR"), r.data);
  r = await admin.post("/users", { ...base, startDate: "2026-02-30" });
  check("impossible date -> 400", isErr(r, 400, "VALIDATION_ERROR"), r.data);
  r = await admin.post("/users", { ...base, planId: inactivePlanId });
  check("inactive plan -> 400", isErr(r, 400, "VALIDATION_ERROR"), r.data);
  r = await admin.post("/users", { ...base, planId: 999999 });
  check("unknown plan -> 400", isErr(r, 400, "VALIDATION_ERROR"), r.data);
  r = await admin.post("/users", { ...base, email: "AMIRA@fitsphere.com" });
  check("duplicate email -> 409 EMAIL_ALREADY_EXISTS", isErr(r, 409, "EMAIL_ALREADY_EXISTS"), r.data);
  check("rejected requests left no user/subscription/payment behind",
    (await admin.get("/users?role=ALL")).data.length === before
    && (await admin.get("/subscriptions")).data.length === subsBefore
    && (await admin.get("/payments")).data.length === paysBefore);

  r = await admin.post("/users", base);
  created = r.data;
  check("create 201 with user + subscription + payment", r.status === 201
    && created.message === "Member created successfully with initial subscription and payment"
    && created.user.role === "MEMBER" && created.user.accountStatus === "ACTIVE" && created.user.email === "ahmed@example.com"
    && created.subscription.planId === quarterly.id && created.subscription.status === "ACTIVE"
    && created.payment.amount === 210 && created.payment.paymentStatus === "PAID" && created.payment.paymentDate === "2026-11-26", r.data);
  check("endDate = startDate + 3 months - 1 day (2027-02-25)", created.subscription.endDate === "2027-02-25", created.subscription);
  check("exactly one user, one subscription, one payment added",
    (await admin.get("/users?role=ALL")).data.length === before + 1
    && (await admin.get("/subscriptions")).data.length === subsBefore + 1
    && (await admin.get("/payments")).data.length === paysBefore + 1);
  r = await admin.get(`/payments/subscription/${created.subscription.id}`);
  check("payment is linked to the subscription", r.status === 200 && r.data.id === created.payment.id && r.data.userName === "Ahmed Ali" && r.data.subscriptionId === created.subscription.id, r.data);
  r = await admin.get(`/users/${created.user.id}`);
  check("GET /users/{id} includes createdAt (ISO-8601)", r.status === 200 && /^\d{4}-\d\d-\d\dT\d\d:\d\d:\d\d$/.test(r.data.createdAt), r.data);
  const u = await newMember.login("ahmed@example.com", "initialPassword123");
  check("new member can log in immediately", u.id === created.user.id, u);
  r = await newMember.get("/subscriptions/my");
  check("new member sees a valid subscription with contract keys", r.data.length === 1 && r.data[0].isCurrentlyValid === true && r.data[0].planName === quarterly.name
    && JSON.stringify(Object.keys(r.data[0])) === JSON.stringify(["id", "planId", "planName", "startDate", "endDate", "status", "isCurrentlyValid", "createdAt"]), r.data);
}

// ---------------------------------------------------------------------------
section("Member profile & password");
{
  let r = await amira.get("/users/me");
  check("GET /users/me", r.status === 200 && r.data.fullName === "Amira Ben Salah" && r.data.role === "MEMBER", r.data);
  r = await amira.put("/users/me", { fullName: "Amira B. Salah", phone: "22000000", email: "hack@x.com", role: "ADMIN", accountStatus: "INACTIVE" });
  check("PUT /users/me changes name/phone and ignores email/role/status", r.status === 200 && r.data.user.fullName === "Amira B. Salah" && r.data.user.phone === "22000000"
    && r.data.user.email === "amira@fitsphere.com" && r.data.user.role === "MEMBER" && r.data.user.accountStatus === "ACTIVE", r.data);
  r = await amira.put("/users/me", { phone: "22000000" });
  check("PUT /users/me without fullName -> 400", isErr(r, 400, "VALIDATION_ERROR"), r.data);
  r = await amira.put("/users/me/password", { currentPassword: "wrong", newPassword: "NewPass123" });
  check("wrong current password -> 400 INVALID_CURRENT_PASSWORD", isErr(r, 400, "INVALID_CURRENT_PASSWORD"), r.data);
  r = await amira.put("/users/me/password", { currentPassword: "Member123!", newPassword: "short" });
  check("weak new password -> 400 VALIDATION_ERROR", isErr(r, 400, "VALIDATION_ERROR"), r.data);
  r = await amira.put("/users/me/password", { currentPassword: "Member123!", newPassword: "New Pass1" });
  check("new password with whitespace -> 400", isErr(r, 400, "VALIDATION_ERROR"), r.data);
  r = await amira.put("/users/me/password", { currentPassword: "Member123!", newPassword: "NewPass123" });
  check("password changed", r.status === 200 && r.data.message === "Password changed successfully", r.data);
  const again = new Actor("amira2");
  r = await again.post("/auth/login", { email: "amira@fitsphere.com", password: "Member123!" });
  check("old password no longer works", r.status === 401, r.data);
  r = await again.post("/auth/login", { email: "amira@fitsphere.com", password: "NewPass123" });
  check("new password works", r.status === 200, r.data);
  await amira.put("/users/me/password", { currentPassword: "NewPass123", newPassword: "Member123!" });
}

// ---------------------------------------------------------------------------
section("Booking transaction");
let bookable;
{
  bookable = publicClasses;
  const target = bookable.find((c) => c.name === "Weekend Bootcamp");

  let r = await salma.post("/bookings", { classId: target.id });
  check("expired subscription -> 403 SUBSCRIPTION_REQUIRED", isErr(r, 403, "SUBSCRIPTION_REQUIRED"), r.data);
  r = await youssef.post("/bookings", { classId: 999999 });
  check("unknown class -> 404", isErr(r, 404, "RESOURCE_NOT_FOUND"), r.data);
  r = await youssef.post("/bookings", {});
  check("missing classId -> 400", isErr(r, 400, "VALIDATION_ERROR"), r.data);

  const all = (await admin.get("/classes?status=ALL&includePast=true")).data;
  const cancelled = all.find((c) => c.status === "CANCELLED");
  const completed = all.find((c) => c.status === "COMPLETED");
  r = await youssef.post("/bookings", { classId: cancelled.id });
  check("cancelled class -> 400 CLASS_NOT_BOOKABLE", isErr(r, 400, "CLASS_NOT_BOOKABLE"), r.data);
  r = await youssef.post("/bookings", { classId: completed.id });
  check("completed/past class -> 400 CLASS_NOT_BOOKABLE", isErr(r, 400, "CLASS_NOT_BOOKABLE"), r.data);

  r = await youssef.post("/bookings", { classId: target.id });
  check("book 201 with contract shape", r.status === 201 && r.data.message === "Class booked successfully"
    && JSON.stringify(Object.keys(r.data.booking)) === JSON.stringify(["id", "classId", "bookingDate", "status"])
    && r.data.booking.status === "BOOKED" && r.data.booking.classId === target.id && /^\d{4}-\d\d-\d\dT\d\d:\d\d:\d\d$/.test(r.data.booking.bookingDate), r.data);
  const firstId = r.data.booking.id;
  r = await youssef.post("/bookings", { classId: target.id });
  check("second active booking -> 409 DUPLICATE_BOOKING", isErr(r, 409, "DUPLICATE_BOOKING"), r.data);
  r = await visitor.get(`/classes/${target.id}`);
  check("activeBookingsCount incremented", r.data.activeBookingsCount === target.activeBookingsCount + 1, r.data);

  r = await amira.put(`/bookings/${firstId}/cancel`);
  check("cancelling someone else's booking -> 403 ACCESS_DENIED", isErr(r, 403, "ACCESS_DENIED"), r.data);
  r = await visitor.put(`/bookings/${firstId}/cancel`);
  check("visitor cancel -> 401", isErr(r, 401, "AUTHENTICATION_REQUIRED"), r.data);
  r = await youssef.put(`/bookings/${firstId}/cancel`);
  check("cancel own booking 200", r.status === 200 && r.data.bookingId === firstId && r.data.status === "CANCELLED", r.data);
  r = await visitor.get(`/classes/${target.id}`);
  check("cancellation releases the seat", r.data.activeBookingsCount === target.activeBookingsCount, r.data);
  r = await youssef.put(`/bookings/${firstId}/cancel`);
  check("cancelling twice -> 400", isErr(r, 400, "VALIDATION_ERROR"), r.data);
  r = await youssef.post("/bookings", { classId: target.id });
  check("re-booking after cancel inserts a NEW row", r.status === 201 && r.data.booking.id !== firstId, r.data);
  const secondId = r.data.booking.id;
  r = await youssef.get("/bookings/my");
  const mine = r.data.filter((b) => b.classId === target.id);
  check("history keeps both the cancelled and the active row", mine.length === 2 && mine.some((b) => b.id === firstId && b.status === "CANCELLED") && mine.some((b) => b.id === secondId && b.status === "BOOKED"), mine);
  check("GET /bookings/my has exactly the contract keys",
    JSON.stringify(Object.keys(r.data[0])) === JSON.stringify(["id", "classId", "className", "trainerName", "classDate", "startTime", "endTime", "bookingDate", "status"]), r.data?.[0]);

  const past = r.data.find((b) => b.status === "BOOKED" && b.classDate < TODAY);
  r = await youssef.put(`/bookings/${past.id}/cancel`);
  check("member cannot cancel after the class started -> 400", isErr(r, 400, "VALIDATION_ERROR"), r.data);
  r = await youssef.put(`/bookings/999999/cancel`);
  check("cancel unknown booking -> 404", isErr(r, 404, "RESOURCE_NOT_FOUND"), r.data);

  r = await admin.put(`/bookings/${secondId}/cancel`);
  check("admin can cancel any booking", r.status === 200 && r.data.status === "CANCELLED", r.data);
  r = await admin.get(`/bookings?classId=${target.id}&status=CANCELLED`);
  check("admin booking filters (classId + status)", r.status === 200 && r.data.length === 2 && r.data.every((b) => b.status === "CANCELLED" && b.classId === target.id && b.userName && b.userId), r.data);
  r = await admin.get("/bookings?status=BOOKED");
  check("admin status filter", r.status === 200 && r.data.length > 0 && r.data.every((b) => b.status === "BOOKED"), r.data?.length);
  r = await admin.get("/bookings?status=NOPE");
  check("invalid booking status filter -> 400", isErr(r, 400, "VALIDATION_ERROR"), r.data);
}

// ---------------------------------------------------------------------------
section("Class administration & concurrency (TEST-02)");
{
  const d = addDays(TODAY, 3);
  const t0 = trainers[0].id;
  let r = await admin.post("/classes", { name: "Last Seat", description: "cap 1", trainerId: t0, classDate: d, startTime: "09:00:00", endTime: "10:00:00", capacity: 1 });
  check("create class 201 with contract shape", r.status === 201 && r.data.message === "Class created successfully"
    && JSON.stringify(Object.keys(r.data.class)) === JSON.stringify(["id", "name", "trainerId", "classDate", "startTime", "endTime", "capacity", "status"])
    && r.data.class.capacity === 1 && r.data.class.status === "SCHEDULED" && r.data.class.startTime === "09:00:00" && r.data.class.classDate === d, r.data);
  const lastSeat = r.data.class.id;

  const race = await Promise.all([
    amira.post("/bookings", { classId: lastSeat }),
    youssef.post("/bookings", { classId: lastSeat }),
    newMember.post("/bookings", { classId: lastSeat }),
  ]);
  check("3 members race for the last seat: exactly 1 booked, 2 CLASS_FULL",
    race.filter((x) => x.status === 201).length === 1 && race.filter((x) => isErr(x, 409, "CLASS_FULL")).length === 2,
    race.map((x) => `${x.status}:${x.data?.error}`));
  r = await visitor.get(`/classes/${lastSeat}`);
  check("class has exactly 1 active booking", r.data.activeBookingsCount === 1 && r.data.capacity === 1, r.data);

  r = await admin.post("/classes", { name: "Storm", trainerId: t0, classDate: d, startTime: "11:00", endTime: "12:00", capacity: 10 });
  check("times accepted as HH:mm and returned as HH:mm:ss", r.status === 201 && r.data.class.startTime === "11:00:00" && r.data.class.endTime === "12:00:00", r.data);
  const storm = r.data.class.id;
  const burst = await Promise.all(Array.from({ length: 8 }, () => amira.post("/bookings", { classId: storm })));
  check("8 simultaneous requests by one member: 1 booked, 7 DUPLICATE_BOOKING",
    burst.filter((x) => x.status === 201).length === 1 && burst.filter((x) => isErr(x, 409, "DUPLICATE_BOOKING")).length === 7,
    burst.map((x) => `${x.status}:${x.data?.error}`));

  const valid = { name: "Storm", description: "edited", trainerId: t0, classDate: d, startTime: "11:30:00", endTime: "12:30:00", capacity: 12 };
  r = await admin.put(`/classes/${storm}`, valid);
  check("update class 200", r.status === 200 && r.data.message === "Class updated successfully" && r.data.class.capacity === 12 && r.data.class.startTime === "11:30:00", r.data);
  r = await admin.put(`/classes/${storm}`, { ...valid, capacity: 0 });
  check("capacity 0 -> 400", isErr(r, 400, "VALIDATION_ERROR"), r.data);
  r = await admin.put(`/classes/${lastSeat}`, { name: "Last Seat", trainerId: t0, classDate: d, startTime: "10:00:00", endTime: "09:00:00", capacity: 1 });
  check("end before start -> 400", isErr(r, 400, "VALIDATION_ERROR"), r.data);
  r = await admin.post("/classes", { ...valid, classDate: "2020-01-01" });
  check("class in the past -> 400", isErr(r, 400, "VALIDATION_ERROR"), r.data);
  r = await admin.post("/classes", { ...valid, startTime: "25:00:00" });
  check("invalid time -> 400", isErr(r, 400, "VALIDATION_ERROR"), r.data);
  const inactiveTrainer = (await admin.get("/trainers?all=true")).data.find((t) => !t.isActive);
  r = await admin.post("/classes", { ...valid, trainerId: inactiveTrainer.id });
  check("inactive trainer cannot get a new class -> 400", isErr(r, 400, "VALIDATION_ERROR"), r.data);
  r = await admin.post("/classes", { ...valid, trainerId: 999999 });
  check("unknown trainer -> 400", isErr(r, 400, "VALIDATION_ERROR"), r.data);
  r = await admin.put(`/classes/999999`, valid);
  check("update unknown class -> 404", isErr(r, 404, "RESOURCE_NOT_FOUND"), r.data);

  r = await admin.put(`/classes/${lastSeat}/cancel`);
  check("cancel class", r.status === 200 && r.data.status === "CANCELLED", r.data);
  r = await visitor.get(`/classes/${lastSeat}`);
  check("cancelled class is no longer bookable", r.data.status === "CANCELLED" && r.data.isBookable === false, r.data);
  r = await admin.get(`/bookings?classId=${lastSeat}`);
  check("bookings of a cancelled class are preserved", r.data.length === 1 && r.data[0].status === "BOOKED", r.data);
  r = await admin.put(`/classes/${storm}/complete`);
  check("complete class", r.status === 200 && r.data.status === "COMPLETED", r.data);
  r = await admin.put(`/classes/${storm}/cancel`);
  check("a completed class cannot be cancelled -> 400", isErr(r, 400, "VALIDATION_ERROR"), r.data);
}

// ---------------------------------------------------------------------------
section("Subscription renewal & payments");
{
  const salmaUser = (await salma.get("/auth/me")).data;
  const monthly = plans.find((p) => p.durationMonths === 1);
  let r = await admin.post("/subscriptions", { userId: salmaUser.id, planId: monthly.id, startDate: TODAY, amount: 80.0, paymentDate: TODAY });
  check("renewal 201 with subscription + payment", r.status === 201 && r.data.message === "Subscription renewed successfully"
    && r.data.subscription.userId === salmaUser.id && r.data.subscription.status === "ACTIVE" && r.data.payment.amount === 80 && r.data.payment.paymentStatus === "PAID", r.data);
  check("renewal endDate is inclusive", r.data.subscription.endDate === inclusiveEnd(TODAY, 1), [r.data.subscription.endDate, inclusiveEnd(TODAY, 1)]);
  const subId = r.data.subscription.id;
  r = await salma.get("/subscriptions/my");
  check("history: 2 subscriptions, new one valid, old one dynamically expired (stored ACTIVE)",
    r.data.length === 2 && r.data[0].isCurrentlyValid === true && r.data[1].isCurrentlyValid === false && r.data[1].status === "ACTIVE", r.data);
  r = await salma.get(`/subscriptions/${subId}`);
  check("owner can read own subscription", r.status === 200 && r.data.id === subId && r.data.userName, r.data);
  r = await amira.get(`/subscriptions/${subId}`);
  check("another member cannot -> 403 ACCESS_DENIED", isErr(r, 403, "ACCESS_DENIED"), r.data);
  r = await admin.get(`/subscriptions/${subId}`);
  check("admin can read any subscription", r.status === 200, r.data);
  r = await salma.post("/bookings", { classId: bookable[0].id });
  check("renewed member can book again", r.status === 201, r.data);
  r = await admin.post("/subscriptions", { userId: 999999, planId: monthly.id, startDate: TODAY, amount: 80, paymentDate: TODAY });
  check("renewal for unknown member -> 404", isErr(r, 404, "RESOURCE_NOT_FOUND"), r.data);
  r = await admin.post("/subscriptions", { userId: salmaUser.id, planId: inactivePlanId, startDate: TODAY, amount: 80, paymentDate: TODAY });
  check("renewal with inactive plan -> 400", isErr(r, 400, "VALIDATION_ERROR"), r.data);
  r = await admin.post("/subscriptions", { userId: salmaUser.id, planId: monthly.id, startDate: TODAY, paymentDate: TODAY });
  check("renewal without amount -> 400", isErr(r, 400, "VALIDATION_ERROR"), r.data);
  r = await admin.get("/subscriptions");
  check("admin list has contract keys", r.status === 200
    && JSON.stringify(Object.keys(r.data[0])) === JSON.stringify(["id", "userId", "userName", "planId", "planName", "startDate", "endDate", "status", "isCurrentlyValid", "createdAt"]), r.data?.[0]);
  check("no orphan from the failed renewals", r.data.filter((s) => s.userId === salmaUser.id).length === 2);
  r = await admin.put(`/subscriptions/${subId}/cancel`);
  check("cancel subscription", r.status === 200 && r.data.status === "CANCELLED", r.data);
  r = await salma.post("/bookings", { classId: bookable[1].id });
  check("cancelled subscription blocks booking", isErr(r, 403, "SUBSCRIPTION_REQUIRED"), r.data);
  r = await admin.put(`/subscriptions/999999/cancel`);
  check("cancel unknown subscription -> 404", isErr(r, 404, "RESOURCE_NOT_FOUND"), r.data);

  r = await admin.get("/payments");
  check("payments audit log with contract keys", r.status === 200 && r.data.length === 6
    && JSON.stringify(Object.keys(r.data[0])) === JSON.stringify(["id", "userId", "userName", "subscriptionId", "amount", "paymentDate", "paymentStatus", "createdAt"]), r.data?.[0]);
  check("one payment per subscription", new Set(r.data.map((p) => p.subscriptionId)).size === r.data.length);
  const one = r.data[0];
  r = await admin.get(`/payments/${one.id}`);
  check("payment by id", r.status === 200 && r.data.id === one.id, r.data);
  r = await admin.get(`/payments/999999`);
  check("unknown payment -> 404", isErr(r, 404, "RESOURCE_NOT_FOUND"), r.data);
}

// ---------------------------------------------------------------------------
section("User administration, soft delete & sessions");
{
  const id = created.user.id;
  let r = await admin.get("/users");
  check("GET /users defaults to MEMBER accounts, with createdAt", r.status === 200 && r.data.every((u) => u.role === "MEMBER" && u.createdAt) && r.data.some((u) => u.id === id), r.data?.length);
  r = await admin.get("/users?role=ADMIN");
  check("role=ADMIN", r.data.length === 1 && r.data[0].role === "ADMIN", r.data);
  r = await admin.get("/users?role=ALL");
  check("role=ALL includes both roles", r.data.some((u) => u.role === "ADMIN") && r.data.some((u) => u.role === "MEMBER"));
  r = await admin.get("/users?status=INACTIVE");
  check("status=INACTIVE", r.data.length >= 1 && r.data.every((u) => u.accountStatus === "INACTIVE"), r.data);
  r = await admin.put(`/users/${id}`, { fullName: "Ahmed B. Ali", email: "ahmed.new@example.com", phone: "87654321" });
  check("admin updates a member", r.status === 200 && r.data.message === "User updated successfully" && r.data.user.email === "ahmed.new@example.com" && r.data.user.role === "MEMBER", r.data);
  r = await admin.put(`/users/${id}`, { fullName: "Ahmed", email: "amira@fitsphere.com", phone: "12345" });
  check("update to an email already taken -> 409", isErr(r, 409, "EMAIL_ALREADY_EXISTS"), r.data);
  r = await admin.get(`/users/999999`);
  check("unknown user -> 404", isErr(r, 404, "RESOURCE_NOT_FOUND"), r.data);

  r = await admin.put(`/users/${id}/status`, { accountStatus: "INACTIVE" });
  check("deactivate member", r.status === 200 && r.data.message === "User status updated to INACTIVE" && r.data.id === id && r.data.accountStatus === "INACTIVE", r.data);
  r = await newMember.get("/auth/me");
  check("deactivated member's live session stops working -> 401", isErr(r, 401, "AUTHENTICATION_REQUIRED"), r.data);
  const blocked = new Actor("blocked");
  r = await blocked.post("/auth/login", { email: "ahmed.new@example.com", password: "initialPassword123" });
  check("deactivated member cannot log in", isErr(r, 401, "INVALID_CREDENTIALS"), r.data);
  r = await admin.get("/subscriptions");
  check("soft delete preserves the member's subscription", r.data.some((s) => s.userId === id));
  r = await admin.put(`/users/${id}/status`, { accountStatus: "ACTIVE" });
  check("reactivate member", r.status === 200 && r.data.accountStatus === "ACTIVE", r.data);
  r = await admin.put(`/users/${id}/status`, { accountStatus: "BANNED" });
  check("invalid status -> 400", isErr(r, 400, "VALIDATION_ERROR"), r.data);
  r = await admin.del(`/users/${id}`);
  check("DELETE /users/{id} = soft delete", r.status === 200 && r.data.accountStatus === "INACTIVE" && /Soft Delete/.test(r.data.message), r.data);
  r = await admin.get(`/users/${id}`);
  check("soft-deleted member still exists", r.status === 200 && r.data.accountStatus === "INACTIVE", r.data);
  const me = (await admin.get("/auth/me")).data;
  r = await admin.del(`/users/${me.id}`);
  check("admin cannot deactivate their own account -> 400", isErr(r, 400, "VALIDATION_ERROR"), r.data);

  r = await amira.post("/auth/logout");
  check("logout 204", r.status === 204 && r.text === "", r.status);
  check("session cookie expired on logout", amira.cookie === "", amira.cookie);
  r = await amira.get("/auth/me");
  check("after logout -> 401", isErr(r, 401, "AUTHENTICATION_REQUIRED"), r.data);
}

// ---------------------------------------------------------------------------
console.log(`\n${passed} passed, ${failed} failed`);
if (failed) {
  console.log("\nFailures:");
  for (const f of failures) console.log(" - " + f);
  process.exit(1);
}
