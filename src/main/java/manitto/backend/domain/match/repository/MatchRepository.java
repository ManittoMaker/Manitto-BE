package manitto.backend.domain.match.repository;

import java.util.Optional;
import manitto.backend.domain.match.entity.Match;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface MatchRepository extends MongoRepository<Match, String> {

    boolean existsByGroupId(String groupId);

    Optional<Match> findByIdempotencyKey(String idempotencyKey);
}
