import { api } from "./api.js";

export const assistantService = {
  chat: (message, history = [], opts = {}) =>
    api.post("/assistant/chat", { message, history }, opts),
};
