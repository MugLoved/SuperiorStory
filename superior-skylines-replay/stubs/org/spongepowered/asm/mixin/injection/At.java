package org.spongepowered.asm.mixin.injection;
import java.lang.annotation.*;
@Target({}) @Retention(RetentionPolicy.CLASS)
public @interface At { String value(); boolean remap() default true; }
