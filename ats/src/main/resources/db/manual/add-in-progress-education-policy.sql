-- Áp dụng cho database PostgreSQL đang dùng trước khi chạy bản backend mới.
-- Không thay đổi tiêu chí học vấn của JD cũ.
ALTER TABLE tbl_job
    ADD COLUMN IF NOT EXISTS allow_in_progress_education boolean NOT NULL DEFAULT false;
