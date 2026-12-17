package manitto.backend.domain.group.entity;

import static manitto.backend.global.util.StringProcessor.isMeaningful;
import static manitto.backend.global.util.StringProcessor.stripBlank;

import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.ToString;
import manitto.backend.global.entity.BaseEntity;
import manitto.backend.global.exception.CustomException;
import manitto.backend.global.exception.ErrorCode;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

@Document(collection = "groups")
@Getter
@Builder
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor(access = AccessLevel.PRIVATE)
@ToString
public class Group extends BaseEntity {

    @Id
    private String id;
    private String leaderName;
    private String groupName;
    private String password;
    @Indexed(name = "idempotency_key", unique = true, partialFilter = "{ 'idempotencyKey': { $exists: true } }")
    private String idempotencyKey;
    private GroupVariant variant;

    @Override
    public void generateNewId() {
        this.id = generateFirestoreId();
    }

    public static Group create(String leaderName, String groupName, String password) {
        return create(leaderName, groupName, password, null);
    }

    public static Group create(String leaderName, String groupName, String password, String idempotencyKey) {
        return create(leaderName, groupName, password, idempotencyKey, null);
    }

    public static Group create(String leaderName, String groupName, String password, String idempotencyKey,
                               GroupVariant variant) {
        if (!isMeaningful(leaderName) || !isMeaningful(groupName) || !isMeaningful(password)) {
            throw new CustomException(ErrorCode.INVALID_PARAMETER);
        }

        return Group.builder()
                .id(generateFirestoreId())
                .leaderName(stripBlank(leaderName))
                .groupName(stripBlank(groupName))
                .password(stripBlank(password))
                .idempotencyKey(idempotencyKey)
                .variant(variant)
                .build();
    }

    public boolean matchesPassword(String password) {
        return this.password.equals(password);
    }

    public boolean isSameRequest(String leaderName, String groupName) {
        return this.leaderName.equals(stripBlank(leaderName)) && this.groupName.equals(stripBlank(groupName));
    }
}
