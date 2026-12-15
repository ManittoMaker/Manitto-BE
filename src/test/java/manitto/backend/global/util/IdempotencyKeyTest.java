package manitto.backend.global.util;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.UUID;
import manitto.backend.global.exception.CustomException;
import manitto.backend.global.exception.ErrorCode;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class IdempotencyKeyTest {

    @Test
    void validate_정상_버전_4_UUID는_통과한다() {
        String key = UUID.randomUUID().toString();

        assertThatCode(() -> IdempotencyKey.validate(key)).doesNotThrowAnyException();
        assertThatCode(() -> IdempotencyKey.validate(key.toUpperCase())).doesNotThrowAnyException();
    }

    @Test
    void validate_정상_키가_없으면_통과한다() {
        assertThatCode(() -> IdempotencyKey.validate(null)).doesNotThrowAnyException();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "00000000-0000-0000-0000-000000000000", // nil UUID
            "6ba7b810-9dad-11d1-80b4-00c04fd430c8", // 버전 1
            "3f9a1c2e-7b4d-4e8f-c0c1-1a2b3c4d5e6f", // variant 불일치
            "3f9a1c2e7b4d4e8fa0c11a2b3c4d5e6f",     // 하이픈 없음
            "3f9a1c2e7b4d4e8fa0c1",                 // 문서 ID 형식
            "1-1-1-1-1",
            "",
            " 3f9a1c2e-7b4d-4e8f-a0c1-1a2b3c4d5e6f"
    })
    void validate_에러_버전_4_UUID_형식이_아니면_거절한다(String key) {
        assertThatThrownBy(() -> IdempotencyKey.validate(key))
                .isInstanceOf(CustomException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.IDEMPOTENCY_KEY_INVALID);
    }
}
