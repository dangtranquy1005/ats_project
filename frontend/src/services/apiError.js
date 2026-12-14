export function apiError(error) {
  if (!error.response) return 'Không kết nối được hệ thống. Vui lòng thử lại sau.';
  const body = error.response.data;
  return body?.error?.message || body?.message || body?.detail ||
    ({
      401: 'Email hoặc mật khẩu không đúng, hoặc phiên đã hết hạn.',
      403: 'Bạn không có quyền thực hiện thao tác này.',
      404: 'Không tìm thấy dữ liệu thuộc tài khoản.',
      409: 'Dữ liệu đã thay đổi hoặc đang được sử dụng. Hãy tải lại và kiểm tra.',
    }[error.response.status]) ||
    `Yêu cầu thất bại (HTTP ${error.response.status}).`;
}
