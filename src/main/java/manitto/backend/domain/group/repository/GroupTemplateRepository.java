package manitto.backend.domain.group.repository;

import com.mongodb.ReadConcern;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import manitto.backend.domain.group.entity.Group;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Repository;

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

    public List<Group> findGroupsByLeaderNameAndGroupName(String leaderName, String groupName) {
        Query query = new Query();
        query.addCriteria(Criteria.where("leaderName").is(leaderName));
        query.addCriteria(Criteria.where("groupName").is(groupName));
        return mongoTemplate.find(query, Group.class);
    }
}
