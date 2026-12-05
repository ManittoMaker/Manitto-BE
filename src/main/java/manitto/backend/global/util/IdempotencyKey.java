package manitto.backend.global.util;

import java.util.regex.Pattern;
import lombok.experimental.UtilityClass;
import manitto.backend.global.exception.CustomException;
import manitto.backend.global.exception.ErrorCode;

@UtilityClass
public class IdempotencyKey {

    public static final String HEADER = "Idempotency-Key";

    private static final Pattern UUID_V4_FORMAT = Pattern.compile(
            "^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-4[0-9a-fA-F]{3}-[89abAB][0-9a-fA-F]{3}-[0-9a-fA-F]{12}$");

    public static void validate(String key) {
        if (key != null && !UUID_V4_FORMAT.matcher(key).matches()) {
            throw new CustomException(ErrorCode.IDEMPOTENCY_KEY_INVALID);
        }
    }
}
