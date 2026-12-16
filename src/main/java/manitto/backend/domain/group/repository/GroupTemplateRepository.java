package manitto.backend.domain.group.repository;

import com.mongodb.ReadConcern;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import manitto.backend.domain.group.entity.Group;
import manitto.backend.global.exception.CustomException;
import manitto.backend.global.exception.ErrorCode;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Repository;

@Slf4j
@Repository
@RequiredArgsConstructor
public class GroupTemplateRepository {

    private final MongoTemplate mongoTemplate;

    // 롤백될 수 있는 문서를 결과로 반환하지 않기 위해 과반의 노드에 복제된 문서만 조회
    public Optional<Group> findCommittedByIdempotencyKey(String idempotencyKey) {
        Query query = new Query(Criteria.where("idempotencyKey").is(idempotencyKey))
                .withReadConcern(ReadConcern.MAJORITY);
        return Optional.ofNullable(mongoTemplate.findOne(query, Group.class));
    }

    public Group findGroupByLeaderNameAndGroupNameAndPassword(String leaderName, String groupName, String password) {
        Query query = new Query();
        query.addCriteria(Criteria.where("leaderName").is(leaderName));
        query.addCriteria(Criteria.where("groupName").is(groupName));
        List<Group> groups = mongoTemplate.find(query, Group.class);

        if (groups.isEmpty()) {
            throw new CustomException(ErrorCode.GROUP_NOT_FOUND);
        }

        List<Group> passwordMatchedGroups = groups.stream()
                .filter(group -> password.equals(group.getPassword()))
                .toList();

        if (passwordMatchedGroups.isEmpty()) {
            groups.forEach(group -> log.info("[GROUP PASSWORD MISMATCH] groupId: [{}], variant: [{}]",
                    group.getId(), group.getVariant()));
            throw new CustomException(ErrorCode.GROUP_PASSWORD_MISMATCH);
        }
        if (passwordMatchedGroups.size() > 1) {
            throw new CustomException(ErrorCode.GROUP_INTEGRITY_VIOLATION);
        }

        return passwordMatchedGroups.get(0);
    }
}
