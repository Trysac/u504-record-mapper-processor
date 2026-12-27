package io.github.trysac.record_mapper_processor;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Repeatable;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** Joins a source component to a target component of a different name. */
@Documented
@Repeatable(Maps.class)
@Retention(RetentionPolicy.CLASS)
@Target(ElementType.METHOD)
public @interface Map {

  /**
   * Name of the source component.
   *
   * @return the source component name
   */
  String from();

  /**
   * Name of the target component.
   *
   * @return the target component name
   */
  String to();
}
