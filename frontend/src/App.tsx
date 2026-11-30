import { Navigate, Route, Routes } from "react-router-dom";
import { AdminPage } from "./pages/AdminPage";
import { LoginPage, RegisterPage } from "./pages/AuthPages";
import { GetTokenPage, LiveTokenPage } from "./pages/CustomerPages";
import { DisplayPage } from "./pages/DisplayPage";
import { PlacePage, PlacesPage } from "./pages/PlacesPage";
import { ProfilePage } from "./pages/ProfilePage";
import { StaffPage } from "./pages/StaffPage";

export function App() {
  return (
    <Routes>
      <Route path="/" element={<LoginPage />} />
      <Route path="/login" element={<Navigate to="/" replace />} />
      <Route path="/register" element={<RegisterPage />} />
      <Route path="/places" element={<PlacesPage />} />
      <Route path="/places/:type" element={<PlacePage />} />
      <Route path="/org/:orgId" element={<GetTokenPage />} />
      <Route path="/org/:orgId/service/:serviceId" element={<GetTokenPage />} />
      <Route path="/token/:tokenId" element={<LiveTokenPage />} />
      <Route path="/profile" element={<ProfilePage />} />
      <Route path="/staff" element={<StaffPage />} />
      <Route path="/display/:orgId" element={<DisplayPage />} />
      <Route path="/admin" element={<AdminPage />} />
      <Route path="*" element={<Navigate to="/" replace />} />
    </Routes>
  );
}
