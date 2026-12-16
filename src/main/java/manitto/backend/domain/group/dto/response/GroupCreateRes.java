package manitto.backend.domain.group.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;
import lombok.Getter;
import manitto.backend.domain.group.entity.GroupVariant;

@Getter
@Builder
public class GroupCreateRes {

    @Schema(description = "생성된 그룹 ID")
    private String groupId;

    @Schema(description = "리더 이름")
    private String leaderName;

    @Schema(description = "그룹 이름")
    private String groupName;

    @Schema(description = "생성된 비밀번호")
    private String password;

    @Schema(description = "매칭 확인 화면 A/B 테스트 구분값 (A: 현재 화면, B: 공유 버튼을 매칭 결과 화면에 표시)")
    private GroupVariant variant;
}
