# Hướng dẫn Khởi chạy Hệ thống ATS Project

Toàn bộ thư viện (Node packages, Python virtualenv, Docker images) **đã được cài đặt đầy đủ 100%**.

---

## ⚡ CÁCH 1: KHỞI ĐỘNG 1-CLICK (KHUYÊN DÙNG)

Mỗi khi bạn mở máy tính muốn làm việc với dự án:

1. Mở ứng dụng **Docker Desktop**.
2. Nhấp đúp chuột vào file: **`start_all.bat`**

> 👉 File này sẽ tự động:
> - Bật PostgreSQL & MinIO trong Docker.
> - Bật cửa sổ **NLP Service** (Port 8000).
> - Bật cửa sổ **Backend Spring Boot** (Port 8081).
> - Bật cửa sổ **Frontend React** (Port 3000).
> - Tự động mở trình duyệt tới: **http://localhost:3000**.

Khi không dùng nữa, bạn chỉ cần nhấp đúp vào: **`stop_all.bat`** để tắt gọn gàng.

---

## 🛠️ CÁCH 2: KHỞI ĐỘNG TỪNG THÀNH PHẦN RIÊNG LẺ

Nếu bạn muốn mở từng cửa sổ để xem log hoặc debug từng phần:

1. **Database & MinIO**: Nhấp đúp file `run_docker.bat`
2. **NLP Service (Port 8000)**: Nhấp đúp file `run_nlp.bat`
3. **Backend (Port 8081)**: Nhấp đúp file `run_backend.bat`
4. **Frontend (Port 3000)**: Nhấp đúp file `run_frontend.bat`
