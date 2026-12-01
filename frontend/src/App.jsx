import React from 'react';
import { Routes, Route } from 'react-router-dom';
import { AuthProvider } from './auth/AuthContext';
import { ToastProvider } from './hooks/useToast';
import { NotificationProvider } from './notifications/NotificationContext';
import ProtectedRoute from './auth/ProtectedRoute';
import AdminRoute from './auth/AdminRoute';
import GlassFilters from './components/GlassFilters';
import Navbar from './components/Navbar';
import SiteFooter from './components/SiteFooter';
import ToastHost from './components/ToastHost';

import Home from './pages/Home';
import Login from './pages/Login';
import Register from './pages/Register';
import AuctionDetail from './pages/AuctionDetail';
import MyBids from './pages/MyBids';
import Notifications from './pages/Notifications';
import NotFound from './pages/NotFound';
import Watchlist from './pages/Watchlist';
import Leaderboard from './pages/Leaderboard';
import Payment from './pages/Payment';

import AdminLayout from './pages/admin/AdminLayout';
import Dashboard from './pages/admin/Dashboard';
import AuctionForm from './pages/admin/AuctionForm';
import ManageAuctions from './pages/admin/ManageAuctions';
import ImportItems from './pages/admin/ImportItems';
import Users from './pages/admin/Users';
import BenchmarkLab from './pages/admin/BenchmarkLab';
import Diagnostics from './pages/admin/Diagnostics';

export default function App() {
  return (
    <AuthProvider>
      <ToastProvider>
        <NotificationProvider>
          <GlassFilters />

        <div className="bg-field" aria-hidden="true">
          <div className="bg-field__blob bg-field__blob--violet" />
          <div className="bg-field__blob bg-field__blob--tide" />
          <div className="bg-field__blob bg-field__blob--coral" />
          <div className="bg-field__noise" />
        </div>

        <div className="app-shell">
          <Navbar />

          <main className="container">
            <Routes>
              <Route path="/" element={<Home />} />
              <Route path="/login" element={<Login />} />
              <Route path="/register" element={<Register />} />
              <Route path="/auctions/:id" element={<AuctionDetail />} />
              <Route
                path="/auctions/:id/payment"
                element={
                  <ProtectedRoute>
                    <Payment />
                  </ProtectedRoute>
                }
              />
              <Route path="/watchlist" element={<Watchlist />} />
              <Route path="/leaderboard" element={<Leaderboard />} />

              <Route
                path="/my-bids"
                element={
                  <ProtectedRoute>
                    <MyBids />
                  </ProtectedRoute>
                }
              />
              <Route
                path="/notifications"
                element={
                  <ProtectedRoute>
                    <Notifications />
                  </ProtectedRoute>
                }
              />

              <Route
                path="/admin"
                element={
                  <AdminRoute>
                    <AdminLayout />
                  </AdminRoute>
                }
              >
                <Route index element={<Dashboard />} />
                <Route path="auctions" element={<ManageAuctions />} />
                <Route path="auctions/new" element={<AuctionForm />} />
                <Route path="auctions/:id/edit" element={<AuctionForm />} />
                <Route path="import" element={<ImportItems />} />
                <Route path="users" element={<Users />} />
                <Route path="lab" element={<BenchmarkLab />} />
                <Route path="diagnostics" element={<Diagnostics />} />
              </Route>

              <Route path="*" element={<NotFound />} />
            </Routes>
          </main>

          <SiteFooter />
        </div>

          <ToastHost />
        </NotificationProvider>
      </ToastProvider>
    </AuthProvider>
  );
}
