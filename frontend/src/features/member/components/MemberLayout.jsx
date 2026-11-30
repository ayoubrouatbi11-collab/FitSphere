import DashboardLayout from "../../../components/common/DashboardLayout.jsx";
import { AssistantProvider } from "../context/AssistantContext.jsx";

export default function MemberLayout() {
  return (
    <AssistantProvider>
      <DashboardLayout role="MEMBER" />
    </AssistantProvider>
  );
}
