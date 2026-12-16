package manitto.backend.domain.group.service;

import java.util.concurrent.ThreadLocalRandom;
import manitto.backend.domain.group.entity.GroupVariant;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class GroupVariantAssigner {

    private final double bRatio;

    public GroupVariantAssigner(@Value("${group.variant.b-ratio}") double bRatio) {
        this.bRatio = bRatio;
    }

    public GroupVariant assign() {
        return ThreadLocalRandom.current().nextDouble() < bRatio ? GroupVariant.B : GroupVariant.A;
    }
}
