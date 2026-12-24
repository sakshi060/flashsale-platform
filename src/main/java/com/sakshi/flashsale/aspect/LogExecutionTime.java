package com.sakshi.flashsale.aspect;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

@Target(ElementType.METHOD)            // can be placed on methods only
@Retention(RetentionPolicy.RUNTIME)    // kept at runtime so Spring can detect it
public @interface LogExecutionTime {
}