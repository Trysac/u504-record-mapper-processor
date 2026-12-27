package io.github.trysac.record_mapper_processor;

import static org.junit.jupiter.api.Assertions.assertEquals;

import net.jqwik.api.ForAll;
import net.jqwik.api.Property;

/** Property tests of a generated mapper. */
class MapperPropertiesTest {

  private static Object mapper;
  private static Class<?> userType;

  private static synchronized Object mapper() throws Exception {
    if (mapper == null) {
      Compilation compilation = Compilation.compile("basic");
      userType = compilation.load("demo.User");
      mapper = compilation.instance("demo.UserMapperImpl");
    }
    return mapper;
  }

  @Property(tries = 50)
  void mappingPreservesEveryComponent(@ForAll String name, @ForAll int age) throws Exception {
    Object current = mapper();
    Object dto = Compilation.call(current, "toDto", Compilation.make(userType, name, age));
    assertEquals(name, Compilation.get(dto, "name"));
    assertEquals(age, Compilation.get(dto, "age"));
  }
}
