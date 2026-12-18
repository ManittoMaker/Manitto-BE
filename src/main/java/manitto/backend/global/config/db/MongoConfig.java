package manitto.backend.global.config.db;

import com.mongodb.observability.ObservabilitySettings;
import io.micrometer.common.KeyValue;
import io.micrometer.observation.ObservationRegistry;
import io.micrometer.observation.transport.SenderContext;
import java.util.concurrent.TimeUnit;
import org.springframework.boot.mongodb.autoconfigure.MongoClientSettingsBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.mongodb.MongoDatabaseFactory;
import org.springframework.data.mongodb.config.EnableMongoAuditing;
import org.springframework.data.mongodb.core.convert.DbRefResolver;
import org.springframework.data.mongodb.core.convert.DefaultDbRefResolver;
import org.springframework.data.mongodb.core.convert.DefaultMongoTypeMapper;
import org.springframework.data.mongodb.core.convert.MappingMongoConverter;
import org.springframework.data.mongodb.core.mapping.MongoMappingContext;

@Configuration
@EnableMongoAuditing
public class MongoConfig {

    // Primary를 찾지 못하면 FE 재시도보다 먼저 실패하도록 기본값 30초에서 줄임
    private static final long SERVER_SELECTION_TIMEOUT_SECONDS = 2;

    @Bean
    public MongoClientSettingsBuilderCustomizer serverSelectionTimeoutCustomizer() {
        return builder -> builder.applyToClusterSettings(cluster ->
                cluster.serverSelectionTimeout(SERVER_SELECTION_TIMEOUT_SECONDS, TimeUnit.SECONDS));
    }

    @Bean
    public MongoClientSettingsBuilderCustomizer mongoObservabilityCustomizer(ObservationRegistry observationRegistry) {
        observationRegistry.observationConfig().observationFilter(context -> {
            KeyValue dbSystem = context.getLowCardinalityKeyValue("db.system.name");
            if (dbSystem == null) {
                dbSystem = context.getHighCardinalityKeyValue("db.system.name");
            }
            if (dbSystem != null && "mongodb".equals(dbSystem.getValue())) {
                context.addLowCardinalityKeyValue(KeyValue.of("peer.service", "mongodb"));
                if (context instanceof SenderContext<?> senderContext) {
                    senderContext.setRemoteServiceName("mongodb");
                }
            }
            return context;
        });

        return builder -> builder.observabilitySettings(
                ObservabilitySettings.micrometerBuilder()
                        .observationRegistry(observationRegistry)
                        .build()
        );
    }

    @Bean
    public MappingMongoConverter mappingMongoConverter(
            MongoDatabaseFactory factory,
            MongoMappingContext context
    ) {
        // _class 필드 자동 생성 방지
        DbRefResolver resolver = new DefaultDbRefResolver(factory);
        MappingMongoConverter converter = new MappingMongoConverter(resolver, context);
        converter.setTypeMapper(new DefaultMongoTypeMapper(null));
        return converter;
    }
}
