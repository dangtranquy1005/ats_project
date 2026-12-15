package ATS;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.boot.test.context.SpringBootTest;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;

@EnabledIfEnvironmentVariable(named = "ATS_RUN_DB_TESTS", matches = "true")
@SpringBootTest
class AtsApplicationTests {

    @Test
    void contextLoads_khiKhoiDongUngDung_khongNemNgoaiLe() {
        // Arrange

        // Act
        Runnable loadContext = () -> {
            // Spring context đã được nạp bởi @SpringBootTest; không cần thao tác thêm.
        };
        loadContext.run();

        // Assert
        assertDoesNotThrow(loadContext::run);
    }

}
