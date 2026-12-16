package manitto.backend.observability;

import io.micrometer.tracing.Tracer;
import org.springframework.stereotype.Component;

@Component
public class TracingInitializer {

    public TracingInitializer(Tracer tracer) {
        MethodTracingAspect.setTracer(tracer);
    }
}
