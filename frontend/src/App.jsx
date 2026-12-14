import React from 'react';
import { useApp } from './context/AppContext';
import Navbar from './components/Navbar';
import Sidebar from './components/Sidebar';
import ToastContainer from './components/ToastContainer';

// Screens
import AuthScreen from './components/screens/AuthScreen';
import JdScreen from './components/screens/JdScreen';
import UploadScreen from './components/screens/UploadScreen';
import RankingScreen from './components/screens/RankingScreen';
import ReportScreen from './components/screens/ReportScreen';
import SkillsScreen from './components/screens/SkillsScreen';
import AdminUsersScreen from './components/screens/AdminUsersScreen';
import AccountScreen from './components/screens/AccountScreen';
import ErrorsScreen from './components/screens/ErrorsScreen';

// Modals
import ModalWeights from './components/modals/ModalWeights';
import ModalCreateJd from './components/modals/ModalCreateJd';
import ModalSkillPick from './components/modals/ModalSkillPick';
import ModalConfirm from './components/modals/ModalConfirm';

export default function App() {
  const { activeScreen, isAuthenticated, authLoading, activeJobId, scoreReport, can, switchTab } = useApp();
  const isAuth = !isAuthenticated || activeScreen === 'screen-auth';
  if (authLoading) return <div className="h-screen flex items-center justify-center text-slate-600">Đang xác thực phiên đăng nhập…</div>;

  return (
    <div className="flex flex-col h-screen overflow-hidden select-none bg-[#F8FAFC]">
      {/* Main Application Area */}
      <div className="flex-1 flex overflow-hidden relative">
        {isAuth ? (
          <main className="flex-1 overflow-hidden p-3 flex flex-col">
            <AuthScreen />
          </main>
        ) : (
          <>
            {/* Sidebar Navigation */}
            <Sidebar />

            {/* Right Container */}
            <div className="flex-1 min-w-0 flex flex-col overflow-hidden bg-[#F8FAFC]">
              {/* Topbar */}
              <Navbar />

              {/* Workspace Main View */}
              <main className="flex-1 min-w-0 overflow-hidden p-3.5 flex flex-col">
                {activeScreen === 'screen-jd' && <JdScreen />}

                {activeScreen === 'screen-upload' && <UploadScreen key={activeJobId ?? 'no-job'} />}
                {activeScreen === 'screen-ranking' && <RankingScreen key={activeJobId ?? 'no-job'} />}
                {activeScreen === 'screen-report' && <ReportScreen key={`${activeJobId}:${scoreReport?.cvId}`} />}
                {activeScreen === 'screen-skills' && <SkillsScreen />}
                {activeScreen === 'screen-users' && (can('USER_MANAGE')
                  ? <AdminUsersScreen />
                  : <div className="bg-white border rounded-xl p-8 text-center space-y-3"><h2 className="font-bold text-lg text-rose-700">403 · Không có quyền truy cập</h2><p className="text-sm text-slate-500">Chỉ quản trị viên mới có thể truy cập quản lý người dùng.</p><button onClick={() => switchTab('screen-jd')} className="px-4 py-2 bg-blue-600 text-white rounded-lg text-sm">Về trang chính</button></div>)}
                {activeScreen === 'screen-forbidden' && <div className="bg-white border rounded-xl p-8 text-center space-y-3"><h2 className="font-bold text-lg text-rose-700">403 · Không có quyền truy cập</h2><p className="text-sm text-slate-500">Tài khoản của bạn không được cấp quyền sử dụng chức năng này.</p><button onClick={() => switchTab('screen-jd')} className="px-4 py-2 bg-blue-600 text-white rounded-lg text-sm">Về trang chính</button></div>}
                {activeScreen === 'screen-account' && <AccountScreen />}
                {activeScreen === 'screen-errors' && <ErrorsScreen />}
              </main>
            </div>
          </>
        )}
      </div>

      {/* 3. Global Modals */}
      {isAuthenticated && <>
      <ModalWeights />
      <ModalCreateJd />
      <ModalSkillPick />
      <ModalConfirm />
      </>}

      {/* 4. Global Toast System */}
      <ToastContainer />
    </div>
  );
}
