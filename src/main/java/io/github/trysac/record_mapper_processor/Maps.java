package io.github.trysac.record_mapper_processor;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** Container of repeated {@link Map} annotations. */
@Documented
@Retention(RetentionPolicy.CLASS)
@Target(ElementType.METHOD)
public @interface Maps {

  /**
   * The repeated annotations.
   *
   * @return the annotations
   */
  Map[] value();
}
