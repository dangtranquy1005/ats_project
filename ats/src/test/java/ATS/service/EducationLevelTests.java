package ATS.service;

import ATS.enums.EducationLevel;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class EducationLevelTests {
    @Test void vietnameseEnglishAndAbbreviationsMapToSameLevel() {
        for(String value:new String[]{"Đại học","dai hoc","Cử nhân","Ky su","Bachelor of Science","B.Sc.","B.Eng.","Engineer","UNIVERSITY"})
            assertEquals(EducationLevel.UNIVERSITY,EducationLevel.parse(value).orElseThrow(),value);
        assertEquals(EducationLevel.COLLEGE,EducationLevel.parse("Associate Degree").orElseThrow());
        assertEquals(EducationLevel.MASTER,EducationLevel.parse("Thạc sĩ").orElseThrow());
        assertEquals(EducationLevel.MASTER,EducationLevel.parse("M.Sc.").orElseThrow());
        assertEquals(EducationLevel.DOCTORATE,EducationLevel.parse("Ph.D.").orElseThrow());
        assertEquals(EducationLevel.DOCTORATE,EducationLevel.parse("Tien si").orElseThrow());
    }
    @Test void higherCompletedLevelMeetsMinimumButLowerDoesNot() {
        assertTrue(EducationLevel.MASTER.meets(EducationLevel.UNIVERSITY));
        assertTrue(EducationLevel.UNIVERSITY.meets(EducationLevel.COLLEGE));
        assertFalse(EducationLevel.COLLEGE.meets(EducationLevel.UNIVERSITY));
        assertFalse(EducationLevel.MASTER.meets(EducationLevel.DOCTORATE));
    }
    @Test void emptyUnknownAndUnfinishedEducationAreHandledExplicitly() {
        assertEquals("NONE",EducationLevel.canonicalRequirement(null));
        assertEquals("NONE",EducationLevel.canonicalRequirement("Không yêu cầu"));
        assertEquals("Công nghệ thông tin",EducationLevel.canonicalRequirement("Công nghệ thông tin"));
        assertTrue(EducationLevel.unfinished("Bachelor degree - expected 2028"));
        assertTrue(EducationLevel.unfinished("Đang học thạc sĩ"));
        assertFalse(EducationLevel.unfinished("Bachelor - Graduated 2021"));
    }
    @Test void missingDegreeFallsBackToEducationKeywordsInEitherLanguage() {
        for (String school : new String[]{"Đại học Bách khoa", "DAI HOC Bach Khoa", "Example UNIVERSITY", "Example College"}) {
            assertEquals(EducationLevel.UNIVERSITY, EducationLevel.fromCvEducation(null, school, null), school);
            assertEquals(EducationLevel.UNIVERSITY, EducationLevel.fromCvEducation("", null, school), school);
        }
        for (String school : new String[]{"CAO ĐẲNG Kỹ thuật", "cao dang ky thuat"})
            assertEquals(EducationLevel.COLLEGE, EducationLevel.fromCvEducation(null, school, school), school);
        assertEquals(EducationLevel.NONE, EducationLevel.fromCvEducation(null, null, null));
        assertEquals(EducationLevel.NONE, EducationLevel.fromCvEducation(null, "UniversityX", "collegemate"));
    }
    @Test void explicitDegreeAndUnfinishedStatusTakePriorityOverSchoolKeywords() {
        assertEquals(EducationLevel.COLLEGE, EducationLevel.fromCvEducation("Associate", "Example University", null));
        assertEquals(EducationLevel.UNIVERSITY, EducationLevel.fromCvEducation("Bachelor", "Example College", null));
        assertEquals(EducationLevel.MASTER, EducationLevel.fromCvEducation("Master", "Example University", null));
        assertEquals(EducationLevel.UNIVERSITY, EducationLevel.fromCvEducation("College", "Example College", null));
        assertEquals(EducationLevel.COLLEGE, EducationLevel.fromCvEducation("Associate", "Example College", null));
        assertEquals(EducationLevel.COLLEGE, EducationLevel.fromCvEducation("College - Associate degree", "Example College", null));
        for (String source : new String[]{"Đang học tại Đại học X", "chua tot nghiep dai hoc X",
                "Example University - expected 2028", "Pursuing Bachelor at Example College"})
            assertEquals(EducationLevel.NONE, EducationLevel.fromCvEducation(null, "Example University", source), source);
    }
    @Test void allowingStudyAcceptsTheLevelWithoutChangingTheDefaultPolicy() {
        String source="Hanoi University of Civil Engineering | Information Technology | Expected graduation: 2027";
        assertEquals(EducationLevel.NONE,EducationLevel.fromCvEducation(null,"Hanoi University of Civil Engineering",source));
        assertEquals(EducationLevel.UNIVERSITY,EducationLevel.fromCvEducation(null,"Hanoi University of Civil Engineering",source,true));
        assertEquals(EducationLevel.UNIVERSITY,EducationLevel.fromCvEducation("University",null,source,true));
        assertEquals(EducationLevel.MASTER,EducationLevel.fromCvEducation("Đang học Thạc sĩ",null,null,true));
        assertFalse(EducationLevel.fromCvEducation("Đang học Cao đẳng",null,null,true).meets(EducationLevel.UNIVERSITY));
    }
}
