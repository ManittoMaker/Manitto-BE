package manitto.backend.domain.group.repository;

import java.util.Optional;
import manitto.backend.domain.group.entity.Group;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface GroupRepository extends MongoRepository<Group, String> {

    boolean existsByLeaderNameAndGroupName(String leaderName, String groupName);

    Optional<Group> findByIdempotencyKey(String idempotencyKey);
}
