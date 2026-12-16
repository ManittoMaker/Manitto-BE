package manitto.backend.domain.group.dto.mapper;

import manitto.backend.domain.group.dto.response.GroupCountRes;
import manitto.backend.domain.group.dto.response.GroupCreateRes;
import manitto.backend.domain.group.dto.response.GroupGetNameRes;
import manitto.backend.domain.group.entity.GroupVariant;

public class GroupDtoMapper {

    public static GroupCreateRes toGroupCreateRes(String groupId, String leaderName, String groupName,
                                                  String password, GroupVariant variant) {
        return GroupCreateRes.builder()
                .groupId(groupId)
                .leaderName(leaderName)
                .groupName(groupName)
                .password(password)
                .variant(variant)
                .build();
    }

    public static GroupCountRes toGroupCountRes(int count) {
        return GroupCountRes.builder()
                .count(count)
                .build();
    }

    public static GroupGetNameRes toGroupGetNameRes(String groupName) {
        return GroupGetNameRes.builder()
                .groupName(groupName)
                .build();
    }
}
