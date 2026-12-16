package manitto.backend.domain.group.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.stream.IntStream;
import manitto.backend.domain.group.entity.GroupVariant;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("unit")
class GroupVariantAssignerTest {

    @Test
    void assign_정상_B_비율이_0이면_모두_A를_배정한다() {
        GroupVariantAssigner assigner = new GroupVariantAssigner(0);

        assertThat(IntStream.range(0, 100).mapToObj(i -> assigner.assign()))
                .containsOnly(GroupVariant.A);
    }

    @Test
    void assign_정상_B_비율이_1이면_모두_B를_배정한다() {
        GroupVariantAssigner assigner = new GroupVariantAssigner(1);

        assertThat(IntStream.range(0, 100).mapToObj(i -> assigner.assign()))
                .containsOnly(GroupVariant.B);
    }
}
