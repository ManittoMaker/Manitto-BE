package manitto.backend.observability;

import io.micrometer.tracing.Span;
import io.micrometer.tracing.Tracer;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;

@Aspect
public class MethodTracingAspect {

    private static volatile Tracer tracer;

    public static void setTracer(Tracer tracer) {
        MethodTracingAspect.tracer = tracer;
    }

    @Around("""
            (
                execution(* manitto.backend.domain..*.*(..))
                || execution(* manitto.backend.global.util..*.*(..))
            )
            && !within(manitto.backend.observability..*)
            """)
    public Object trace(ProceedingJoinPoint joinPoint) throws Throwable {
        Tracer currentTracer = tracer;

        if (currentTracer == null) {
            return joinPoint.proceed();
        }

        String className = joinPoint.getSignature().getDeclaringType().getSimpleName();
        String methodName = joinPoint.getSignature().getName();
        Span span = currentTracer.nextSpan()
                .name(className + "." + methodName)
                .start();

        try (Tracer.SpanInScope scope = currentTracer.withSpan(span)) {
            return joinPoint.proceed();
        } catch (Throwable e) {
            try {
                span.error(e);
            } catch (Exception tracingException) {
            }
            throw e;
        } finally {
            try {
                span.end();
            } catch (Exception tracingException) {
                span.end();
            }
        }
    }
}
