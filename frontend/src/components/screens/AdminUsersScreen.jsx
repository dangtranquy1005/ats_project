import React, { useCallback, useEffect, useRef, useState } from 'react';
import { useApp } from '../../context/AppContext';
import { adminUsersAPI, apiError } from '../../services/api';
import { ROLES, ROLE_LABELS } from '../../services/permissions';

const inputClass = 'w-full border border-slate-300 rounded-lg px-3 py-2 text-sm bg-white';
const buttonClass = 'px-3 py-2 rounded-lg border border-slate-300 text-sm hover:bg-slate-50 disabled:opacity-50 disabled:cursor-not-allowed';

export default function AdminUsersScreen() {
  const { user: currentUser, showToast } = useApp();
  const [search, setSearch] = useState('');
  const [roleFilter, setRoleFilter] = useState('');
  const [statusFilter, setStatusFilter] = useState('');
  const [page, setPage] = useState(0);
  const [data, setData] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [busyId, setBusyId] = useState(null);
  const [showCreate, setShowCreate] = useState(false);
  const [form, setForm] = useState({ fullName: '', email: '', password: '', role: 'RECRUITER' });
  const [formError, setFormError] = useState('');
  const [creating, setCreating] = useState(false);
  const mounted = useRef(true);

  useEffect(() => {
    mounted.current = true;
    return () => { mounted.current = false; };
  }, []);

  const load = useCallback((signal) => {
    setLoading(true);
    setError('');
    return adminUsersAPI.list({ search, role: roleFilter, status: statusFilter, page, size: 15, signal })
      .then(res => {
        if (mounted.current && !signal?.aborted) setData(res);
      })
      .catch(err => {
        if (mounted.current && !signal?.aborted) setError(apiError(err));
      })
      .finally(() => {
        if (mounted.current && !signal?.aborted) setLoading(false);
      });
  }, [search, roleFilter, statusFilter, page]);

  useEffect(() => {
    const controller = new AbortController();
    const timer = setTimeout(() => load(controller.signal), 200);
    return () => {
      clearTimeout(timer);
      controller.abort();
    };
  }, [load]);

  const changeRole = async (target, nextRole) => {
    if (nextRole === target.role || busyId) return;
    setBusyId(target.id);
    try {
      const updated = await adminUsersAPI.updateRole(target.id, nextRole);
      if (!mounted.current) return;
      setData(prev => prev ? { ...prev, content: prev.content.map(u => u.id === target.id ? updated : u) } : prev);
      showToast('Đã cập nhật vai trò', `${target.email} → ${ROLE_LABELS[nextRole] || nextRole}`, 'success');
    } catch (err) {
      if (mounted.current) showToast('Không đổi được vai trò', apiError(err), 'error');
    } finally {
      if (mounted.current) setBusyId(null);
    }
  };

  const toggleStatus = async (target) => {
    if (busyId) return;
    const nextStatus = target.userStatus === 'LOCKED' ? 'ACTIVE' : 'LOCKED';
    setBusyId(target.id);
    try {
      const updated = await adminUsersAPI.updateStatus(target.id, nextStatus);
      if (!mounted.current) return;
      setData(prev => prev ? { ...prev, content: prev.content.map(u => u.id === target.id ? updated : u) } : prev);
      showToast(
        nextStatus === 'LOCKED' ? 'Đã khóa tài khoản' : 'Đã mở khóa tài khoản',
        target.email,
        'success'
      );
    } catch (err) {
      if (mounted.current) showToast('Không cập nhật được trạng thái', apiError(err), 'error');
    } finally {
      if (mounted.current) setBusyId(null);
    }
  };

  const submitCreate = async (e) => {
    e.preventDefault();
    if (creating) return;
    setFormError('');
    setCreating(true);
    try {
      await adminUsersAPI.create(form);
      if (!mounted.current) return;
      setShowCreate(false);
      setForm({ fullName: '', email: '', password: '', role: 'RECRUITER' });
      showToast('Đã tạo tài khoản', 'Người dùng mới có thể đăng nhập ngay.', 'success');
      setPage(0);
      load();
    } catch (err) {
      if (mounted.current) setFormError(apiError(err));
    } finally {
      if (mounted.current) setCreating(false);
    }
  };

  return (
    <div id="screen-users" className="h-full overflow-auto space-y-4 select-text">
      <div className="bg-white border rounded-xl p-5 flex flex-wrap justify-between items-center gap-3">
        <div>
          <h1 className="font-bold text-lg">Quản lý người dùng &amp; Phân quyền (RBAC)</h1>
          <p className="text-sm text-slate-500 mt-1">Cấp vai trò hệ thống và khóa/mở khóa quyền truy cập tài khoản.</p>
        </div>
        <div className="flex gap-2">
          <button className={buttonClass} disabled={loading} onClick={() => load()}>Tải lại</button>
          <button
            className="px-4 py-2 bg-blue-600 text-white rounded-lg text-sm font-semibold hover:bg-blue-700"
            onClick={() => { setFormError(''); setShowCreate(true); }}
          >
            Tạo người dùng
          </button>
        </div>
      </div>

      <div className="bg-white border rounded-xl p-4 grid grid-cols-1 sm:grid-cols-4 gap-3">
        <input
          aria-label="Tìm người dùng"
          placeholder="Tìm theo họ tên hoặc email…"
          value={search}
          onChange={e => { setSearch(e.target.value); setPage(0); }}
          className={`${inputClass} sm:col-span-2`}
        />
        <select
          aria-label="Lọc vai trò"
          value={roleFilter}
          onChange={e => { setRoleFilter(e.target.value); setPage(0); }}
          className={inputClass}
        >
          <option value="">Tất cả vai trò</option>
          {ROLES.map(r => <option key={r} value={r}>{ROLE_LABELS[r]} ({r})</option>)}
        </select>
        <select
          aria-label="Lọc trạng thái"
          value={statusFilter}
          onChange={e => { setStatusFilter(e.target.value); setPage(0); }}
          className={inputClass}
        >
          <option value="">Tất cả trạng thái</option>
          <option value="ACTIVE">Đang hoạt động</option>
          <option value="LOCKED">Đã khóa</option>
        </select>
      </div>

      {error && <p role="alert" className="bg-rose-50 text-rose-700 rounded-lg p-4 text-sm">{error}</p>}

      <div className="bg-white border rounded-xl overflow-hidden">
        {loading && !data ? (
          <p role="status" className="p-6 text-sm text-slate-500">Đang tải danh sách tài khoản…</p>
        ) : (
          <div className="overflow-x-auto">
            <table className="w-full text-left text-sm">
              <thead className="bg-slate-50 text-xs text-slate-500 border-b">
                <tr>
                  <th className="p-3">Người dùng</th>
                  <th className="p-3">Vai trò</th>
                  <th className="p-3">Trạng thái</th>
                  <th className="p-3 text-right">Thao tác</th>
                </tr>
              </thead>
              <tbody className="divide-y">
                {(data?.content || []).map(item => {
                  const isSelf = item.id === currentUser?.id;
                  const locked = item.userStatus === 'LOCKED';
                  return (
                    <tr key={item.id} className="hover:bg-slate-50">
                      <td className="p-3">
                        <p className="font-semibold text-slate-900">
                          {item.fullName} {isSelf && <span className="text-xs text-blue-600">(Bạn)</span>}
                        </p>
                        <p className="text-xs text-slate-500 font-mono">{item.email}</p>
                      </td>
                      <td className="p-3">
                        <select
                          aria-label={`Vai trò của ${item.email}`}
                          value={item.role}
                          disabled={isSelf || busyId === item.id}
                          title={isSelf ? 'Không thể tự đổi vai trò của chính mình' : ''}
                          onChange={e => changeRole(item, e.target.value)}
                          className="border border-slate-300 rounded-lg px-2.5 py-1.5 text-xs bg-white disabled:opacity-60"
                        >
                          {ROLES.map(r => <option key={r} value={r}>{ROLE_LABELS[r]} ({r})</option>)}
                        </select>
                      </td>
                      <td className="p-3">
                        <span className={`px-2 py-1 rounded-full text-xs font-semibold ${
                          locked ? 'bg-rose-50 text-rose-700' : 'bg-emerald-50 text-emerald-700'
                        }`}>
                          {locked ? 'Đã khóa' : 'Đang hoạt động'}
                        </span>
                      </td>
                      <td className="p-3 text-right">
                        <button
                          disabled={isSelf || busyId === item.id}
                          title={isSelf ? 'Không thể tự khóa tài khoản đang đăng nhập' : ''}
                          onClick={() => toggleStatus(item)}
                          className={`${buttonClass} text-xs ${locked ? 'text-emerald-700 border-emerald-200' : 'text-rose-700 border-rose-200'}`}
                        >
                          {locked ? 'Mở khóa' : 'Khóa tài khoản'}
                        </button>
                      </td>
                    </tr>
                  );
                })}
              </tbody>
            </table>
            {!loading && !(data?.content || []).length && (
              <p className="p-8 text-center text-sm text-slate-500">Không tìm thấy tài khoản phù hợp.</p>
            )}
          </div>
        )}

        {data && (
          <div className="flex justify-end items-center gap-3 p-3 border-t text-xs">
            <span>{data.totalElements} tài khoản · Trang {page + 1}/{Math.max(1, data.totalPages)}</span>
            <button className={buttonClass} disabled={page === 0 || loading} onClick={() => setPage(p => p - 1)}>Trang trước</button>
            <button className={buttonClass} disabled={page + 1 >= data.totalPages || loading} onClick={() => setPage(p => p + 1)}>Trang sau</button>
          </div>
        )}
      </div>

      {showCreate && (
        <div className="fixed inset-0 bg-slate-900/50 flex items-center justify-center p-4 z-40">
          <form onSubmit={submitCreate} role="dialog" aria-modal="true" aria-label="Tạo người dùng mới" className="bg-white rounded-2xl p-6 max-w-md w-full space-y-4">
            <h2 className="font-bold text-lg">Tạo tài khoản người dùng</h2>
            <label className="block text-sm">
              Họ và tên
              <input
                required
                maxLength={255}
                className={inputClass}
                value={form.fullName}
                onChange={e => setForm(prev => ({ ...prev, fullName: e.target.value }))}
              />
            </label>
            <label className="block text-sm">
              Email
              <input
                required
                type="email"
                maxLength={255}
                className={inputClass}
                value={form.email}
                onChange={e => setForm(prev => ({ ...prev, email: e.target.value }))}
              />
            </label>
            <label className="block text-sm">
              Mật khẩu (tối thiểu 8 ký tự)
              <input
                required
                type="password"
                minLength={8}
                className={inputClass}
                value={form.password}
                onChange={e => setForm(prev => ({ ...prev, password: e.target.value }))}
              />
            </label>
            <label className="block text-sm">
              Vai trò
              <select
                className={inputClass}
                value={form.role}
                onChange={e => setForm(prev => ({ ...prev, role: e.target.value }))}
              >
                {ROLES.map(r => <option key={r} value={r}>{ROLE_LABELS[r]} ({r})</option>)}
              </select>
            </label>
            {formError && <p role="alert" className="text-sm text-rose-700">{formError}</p>}
            <div className="flex justify-end gap-2">
              <button type="button" disabled={creating} className={buttonClass} onClick={() => setShowCreate(false)}>Hủy</button>
              <button disabled={creating} className="bg-blue-600 text-white px-4 py-2 rounded-lg text-sm font-semibold disabled:opacity-50">
                {creating ? 'Đang tạo…' : 'Tạo tài khoản'}
              </button>
            </div>
          </form>
        </div>
      )}
    </div>
  );
}
