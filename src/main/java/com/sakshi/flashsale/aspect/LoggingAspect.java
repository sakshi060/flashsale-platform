package com.sakshi.flashsale.aspect;

import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.JoinPoint;
import org.aspectj.lang.annotation.AfterReturning;
import org.aspectj.lang.annotation.AfterThrowing;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.annotation.Before;
import org.aspectj.lang.annotation.Pointcut;
import org.springframework.stereotype.Component;

import java.util.Arrays;

@Slf4j
@Aspect
@Component
public class LoggingAspect {

    // Every method of any class under com.sakshi.flashsale whose name ends with "Service"
    @Pointcut("execution(* com.sakshi.flashsale..*Service.*(..))")
    public void allServiceMethods() {
    }

    // Runs before the service method
    @Before("allServiceMethods()")
    public void beforeServiceCall(JoinPoint joinPoint) {
        log.info("Calling {} with args {}",
                joinPoint.getSignature().toShortString(),
                Arrays.toString(joinPoint.getArgs()));
    }

    // Runs only if the method finished without an exception
    @AfterReturning(pointcut = "allServiceMethods()", returning = "result")
    public void afterServiceReturn(JoinPoint joinPoint, Object result) {
        log.info("{} returned successfully", joinPoint.getSignature().toShortString());
    }

    // Runs only if the method threw; the exception still propagates to the caller
    @AfterThrowing(pointcut = "allServiceMethods()", throwing = "exception")
    public void afterServiceThrow(JoinPoint joinPoint, Exception exception) {
        log.warn("{} threw {}: {}",
                joinPoint.getSignature().toShortString(),
                exception.getClass().getSimpleName(),
                exception.getMessage());
    }
}