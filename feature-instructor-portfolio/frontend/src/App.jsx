import React from "react";
import { BrowserRouter, Routes, Route } from "react-router-dom";
// Student Auth, Dashboard & Wishlist
import StudentPortalPage from "./pages/StudentPortalPage";
// Feature 5: instructor portfolios
import InstructorListPage from "./pages/InstructorListPage";
import InstructorPortfolioPage from "./pages/InstructorPortfolioPage";
// Feature 8: landing page builder
import LandingPageListPage from "./pages/LandingPageListPage";
import LandingPageBuilderPage from "./pages/LandingPageBuilderPage";
import LandingPageViewPage from "./pages/LandingPageViewPage";
import BuilderRoleGuard from "./components/BuilderRoleGuard";

export default function App() {
  return (
    <BrowserRouter>
      <Routes>
        <Route path="/" element={<StudentPortalPage />} />
        <Route path="/dashboard" element={<StudentPortalPage />} />
        <Route path="/login" element={<StudentPortalPage />} />

        {/* Feature 5 */}
        <Route path="/instructors" element={<InstructorListPage />} />
        <Route path="/instructors/:id" element={<InstructorPortfolioPage />} />

        {/* Feature 8 (Instructors & Affiliates only; public /view/:slug stays open) */}
        <Route
          path="/builder"
          element={
            <BuilderRoleGuard>
              <LandingPageListPage />
            </BuilderRoleGuard>
          }
        />
        <Route
          path="/builder/new"
          element={
            <BuilderRoleGuard>
              <LandingPageBuilderPage />
            </BuilderRoleGuard>
          }
        />
        <Route
          path="/builder/:id"
          element={
            <BuilderRoleGuard>
              <LandingPageBuilderPage />
            </BuilderRoleGuard>
          }
        />
        <Route path="/builder/view/:slug" element={<LandingPageViewPage />} />
      </Routes>
    </BrowserRouter>
  );
}
