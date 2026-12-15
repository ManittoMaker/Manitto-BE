package manitto.backend.domain.match.repository;

import com.mongodb.ReadConcern;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import manitto.backend.domain.match.entity.Match;
import manitto.backend.domain.match.entity.MatchResult;
import manitto.backend.global.exception.CustomException;
import manitto.backend.global.exception.ErrorCode;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class MatchTemplateRepository {

    private final MongoTemplate mongoTemplate;

    // 롤백될 수 있는 문서를 결과로 반환하지 않기 위해 과반의 노드에 복제된 문서만 조회
    public Optional<Match> findCommittedByIdempotencyKey(String idempotencyKey) {
        Query query = new Query(Criteria.where("idempotencyKey").is(idempotencyKey))
                .withReadConcern(ReadConcern.MAJORITY);
        return Optional.ofNullable(mongoTemplate.findOne(query, Match.class));
    }

    public MatchResult findMatchResultByGroupIdAndGiverAndPassword(String groupId, String giver, String password) {
        Match match = findMatchByGroupId(groupId);

        MatchResult matchResult = match.getMatches().stream()
                .filter(result -> giver.equals(result.getGiver()))
                .findFirst()
                .orElseThrow(() -> new CustomException(ErrorCode.MATCH_MEMBER_NOT_FOUND));

        if (!password.equals(matchResult.getPassword())) {
            throw new CustomException(ErrorCode.MATCH_PASSWORD_MISMATCH);
        }

        return matchResult;
    }

    public Match findMatchByGroupId(String groupId) {
        Query query = new Query();
        query.addCriteria(Criteria.where("groupId").is(groupId));
        List<Match> matches = mongoTemplate.find(query, Match.class);

        if (matches.isEmpty()) {
            throw new CustomException(ErrorCode.MATCH_NOT_FOUND);
        }
        if (matches.size() > 1) {
            throw new CustomException(ErrorCode.MATCH_INTEGRITY_VIOLATION);
        }

        return matches.get(0);
    }
}
