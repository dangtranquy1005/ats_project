package ATS.enums;

import java.text.Normalizer;
import java.util.Locale;
import java.util.Optional;

/** Cấp học dùng khi so khớp; giữ nguyên bằng cấp gốc trong CV để HR đối chiếu. */
public enum EducationLevel {
    NONE(0), COLLEGE(1), UNIVERSITY(2), MASTER(3), DOCTORATE(4);
    private final int rank;
    EducationLevel(int rank) { this.rank = rank; }
    public boolean meets(EducationLevel required) { return rank >= required.rank; }
    public static String fold(String value) {
        return Normalizer.normalize(value == null ? "" : value, Normalizer.Form.NFKD)
                .replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT).replace('đ','d')
                .replaceAll("[^a-z0-9]+", " ").strip();
    }
    public static Optional<EducationLevel> parse(String value) {
        String text=fold(value);
        if (text.isBlank() || text.equals("none") || text.equals("khong yeu cau")
                || text.equals("khong bat buoc")) return Optional.of(NONE);
        if (text.matches(".*\\b(doctorate|doctoral|phd|ph d|doctor of philosophy|tien si)\\b.*")) return Optional.of(DOCTORATE);
        if (text.matches(".*\\b(master|masters|msc|m sc|mba|m eng|meng|thac si)\\b.*")) return Optional.of(MASTER);
        if (text.matches(".*\\b(university|bachelor|bachelors|bsc|b sc|ba|b a|beng|b eng|bs|engineer|dai hoc|cu nhan|ky su)\\b.*")) return Optional.of(UNIVERSITY);
        if (text.matches(".*\\b(college|associate|associates|cao dang)\\b.*")) return Optional.of(COLLEGE);
        return Optional.empty();
    }
    public static boolean unfinished(String source) {
        return fold(source).matches(".*\\b(in progress|pursuing|expected|anticipated|candidate|not graduated|chua tot nghiep|dang hoc|du kien|dang theo hoc)\\b.*");
    }
    /**
     * Ưu tiên bằng cấp cụ thể. Nếu thiếu bằng cấp, chấp nhận từ khóa cấp học
     * trong tên trường/đoạn học vấn theo quy tắc matching của hệ thống.
     * Đây là suy luận từ CV, không xác minh ứng viên đã nhận bằng.
     */
    public static EducationLevel fromCvEducation(String degree, String institution, String sourceText) {
        return fromCvEducation(degree, institution, sourceText, false);
    }
    public static EducationLevel fromCvEducation(String degree, String institution, String sourceText,
                                                  boolean allowInProgress) {
        if (!allowInProgress && (unfinished(degree) || unfinished(sourceText))) return NONE;
        var explicit = parse(degree).filter(level -> level != NONE);
        if (explicit.isPresent()) {
            // Chính sách matching CV: College cũng đáp ứng Đại học. Chỉ áp dụng khi
            // không ghi rõ Associate/Cao đẳng; không đổi cấp COLLEGE trong yêu cầu JD.
            String text = fold(degree);
            if (explicit.get() == COLLEGE && text.matches(".*\\bcollege\\b.*")
                    && !text.matches(".*\\b(associate|associates|cao dang)\\b.*")) return UNIVERSITY;
            return explicit.get();
        }
        // Chỉ gọi với một bản ghi học vấn, không quét toàn bộ CV hoặc chuyên ngành.
        // Không suy ra Master/Doctorate từ tên trường khi CV không ghi bằng cấp.
        String text = fold(institution) + " " + fold(sourceText);
        if (text.matches(".*\\b(university|dai hoc)\\b.*")) return UNIVERSITY;
        if (text.matches(".*\\bcao dang\\b.*")) return COLLEGE;
        if (text.matches(".*\\bcollege\\b.*")) return UNIVERSITY;
        return NONE;
    }
    /** Giữ nguyên yêu cầu văn bản cũ chưa biết cấp học, tránh làm mất dữ liệu khi sửa JD. */
    public static String canonicalRequirement(String value) {
        return parse(value).map(Enum::name).orElse(value == null ? "NONE" : value.strip());
    }
}
