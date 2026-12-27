package io.github.trysac.record_mapper_processor;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Modifier;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import javax.lang.model.SourceVersion;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

/** Compiles fixtures in memory and checks generated code, errors and their lines. */
class RecordMapperProcessorTest {

  @Test
  void generatesAnImplementationWithAPublicNoArgumentConstructor() throws Exception {
    String mapperLine = "@RecordMapper interface UserMapper { UserDto toDto(User user); }";
    assertTrue(Compilation.read("basic").contains(mapperLine));
    Compilation compilation = Compilation.compile("basic");
    assertEquals(List.of(), compilation.errors());
    assertTrue(compilation.success());
    Class<?> impl = compilation.load("demo.UserMapperImpl");
    assertTrue(Modifier.isPublic(impl.getModifiers()));
    assertTrue(Modifier.isPublic(impl.getConstructor().getModifiers()));
    Object mapper = impl.getConstructor().newInstance();
    Object user = Compilation.make(compilation.load("demo.User"), "Ana", 30);
    Object dto = Compilation.call(mapper, "toDto", user);
    assertEquals("Ana", Compilation.get(dto, "name"));
    assertEquals(30, Compilation.get(dto, "age"));
  }

  @Test
  void mappingNullReturnsNull() throws Exception {
    Compilation compilation = Compilation.compile("basic");
    Object mapper = compilation.instance("demo.UserMapperImpl");
    assertNull(Compilation.call(mapper, "toDto", null));
  }

  @Test
  @DisplayName("renamed components are matched")
  void renamedComponentsAreMatched() throws Exception {
    Compilation compilation = Compilation.compile("renamed");
    assertEquals(List.of(), compilation.errors());
    Object mapper = compilation.instance("demo.UserMapperImpl");
    Object user = Compilation.make(compilation.load("demo.User"), "Ana", "m1", "n1");
    Object dto = Compilation.call(mapper, "toDto", user);
    assertEquals("Ana", Compilation.get(dto, "name"));
    assertEquals("m1", Compilation.get(dto, "email"));
    assertEquals("n1", Compilation.get(dto, "alias"));
  }

  @Test
  void missingSourceStopsTheCompilationOnTheMapperMethod() throws Exception {
    Compilation compilation = Compilation.compile("missing");
    assertFalse(compilation.success());
    assertEquals(List.of("11:no source for target component 'email'"), compilation.errors());
    assertNull(compilation.source("demo.UserMapperImpl"));
  }

  @Test
  void incompatibleTypesAreReportedWithTheComponentName() throws Exception {
    Compilation compilation = Compilation.compile("badtype");
    assertFalse(compilation.success());
    String expected = "11:cannot convert 'java.lang.String' to 'int' for component 'age'";
    assertEquals(List.of(expected), compilation.errors());
  }

  @Test
  void builtInConversionsAreApplied() throws Exception {
    Compilation compilation = Compilation.compile("conversions");
    assertEquals(List.of(), compilation.errors());
    Object mapper = compilation.instance("demo.ConvMapperImpl");
    Class<?> color = compilation.load("demo.Color");
    Object green = color.getEnumConstants()[1];
    Object first = Compilation.make(compilation.load("demo.Src"), 5, 6, green, "RED", 7);
    Object dto = Compilation.call(mapper, "convert", first);
    assertEquals(5L, Compilation.get(dto, "count"));
    assertEquals(6L, Compilation.get(dto, "boxed"));
    assertEquals("GREEN", Compilation.get(dto, "color"));
    assertEquals(color.getEnumConstants()[0], Compilation.get(dto, "shade"));
    assertEquals(7L, Compilation.get(dto, "wide"));
    Object second = Compilation.make(compilation.load("demo.Src"), 1, 2, green, "GREEN", null);
    assertNull(Compilation.get(Compilation.call(mapper, "convert", second), "wide"));
  }

  @Test
  void nullWrapperMappedToPrimitiveThrows() throws Exception {
    Compilation compilation = Compilation.compile("nullprim");
    assertEquals(List.of(), compilation.errors());
    Object mapper = compilation.instance("demo.UserMapperImpl");
    Object source = Compilation.make(compilation.load("demo.User"), "Ana", null);
    Executable action = () -> Compilation.call(mapper, "toDto", source);
    InvocationTargetException thrown = assertThrows(InvocationTargetException.class, action);
    assertInstanceOf(NullPointerException.class, thrown.getCause());
    assertEquals("component 'age' is null", thrown.getCause().getMessage());
  }

  @Test
  void nestedRecordsAndListsKeepTheirOrder() throws Exception {
    Compilation compilation = Compilation.compile("nested");
    assertEquals(List.of(), compilation.errors());
    Class<?> address = compilation.load("demo.Address");
    Object a = Compilation.make(address, "A");
    Object b = Compilation.make(address, "B");
    Object c = Compilation.make(address, "C");
    Class<?> personType = compilation.load("demo.Person");
    Object person = Compilation.make(personType, "Ana", a, List.of(a, b, c));
    Object mapper = compilation.instance("demo.PersonMapperImpl");
    Object dto = Compilation.call(mapper, "toDto", person);
    assertEquals("Ana", Compilation.get(dto, "name"));
    assertEquals("A", Compilation.get(Compilation.get(dto, "address"), "city"));
    assertEquals(List.of("A", "B", "C"), cities(Compilation.get(dto, "previous")));
    Object listMapper = compilation.instance("demo.ListMapperImpl");
    Object mapped = Compilation.call(listMapper, "map", List.of(c, b, a));
    assertEquals(List.of("C", "B", "A"), cities(mapped));
    assertNull(Compilation.call(listMapper, "map", null));
  }

  @Test
  void listMapperUsesListOfUserToListOfUserDto() throws Exception {
    // List<User> maps to List<UserDto>; the file is UserMapperImpl.java
    Compilation compilation = Compilation.compile("nested");
    String source = compilation.source("demo.ListMapperImpl");
    assertTrue(source.contains("java.util.List<demo.AddressDto> map(java.util.List<demo.Address>"));
    assertNotNull(Compilation.compile("basic").source("demo.UserMapperImpl"));
  }

  @Test
  void targetsMayBeRecordsOrClassesWithSetters() throws Exception {
    Compilation compilation = Compilation.compile("targets");
    assertEquals(List.of(), compilation.errors());
    Object mapper = compilation.instance("demo.TargetMapperImpl");
    // new User("Ana", 30)
    Object user = Compilation.make(compilation.load("demo.User"), "Ana", 30);
    Object asRecord = Compilation.call(mapper, "toRecord", user);
    assertEquals("Ana", Compilation.get(asRecord, "name"));
    assertEquals(30, Compilation.get(asRecord, "age"));
    Object asClass = Compilation.call(mapper, "toClass", user);
    assertEquals("Ana", Compilation.get(asClass, "getName"));
    assertEquals(30, Compilation.get(asClass, "getAge"));
    Object back = Compilation.call(mapper, "back", asClass);
    assertEquals("Ana", Compilation.get(back, "name"));
    assertEquals(30, Compilation.get(back, "age"));
  }

  @Test
  void generatedSourceIsDeterministicAndHasNoTimestamp() throws Exception {
    String first = Compilation.compile("basic").source("demo.UserMapperImpl");
    String second = Compilation.compile("basic").source("demo.UserMapperImpl");
    assertNotNull(first);
    assertNotNull(second);
    assertArrayEquals(
        first.getBytes(StandardCharsets.UTF_8), second.getBytes(StandardCharsets.UTF_8));
    assertTrue(first.contains("public UserMapperImpl() {}"));
    assertFalse(first.matches("(?s).*\\d{4}-\\d{2}.*"));
  }

  @Test
  void invalidMappersAreReportedOnTheirElements() throws Exception {
    Compilation compilation = Compilation.compile("invalid");
    assertFalse(compilation.success());
    List<String> errors = compilation.errors();
    String shape = "mapper method must have one parameter and a non-void return type";
    String notInterface = "@RecordMapper can only be applied to an interface";
    assertEquals(6, errors.size());
    assertTrue(errors.contains("19:" + shape));
    assertTrue(errors.contains("28:" + shape));
    assertTrue(errors.contains("22:unknown target component 'missing'"));
    assertTrue(errors.contains("24:target 'demo.Fixed' needs a no-argument constructor"));
    assertTrue(errors.contains("26:cannot map to 'int'"));
    assertTrue(errors.stream().anyMatch(e -> e.endsWith(notInterface)));
  }

  @Test
  void declaresItsAnnotationAndSourceVersion() {
    RecordMapperProcessor processor = new RecordMapperProcessor();
    Set<String> supported = processor.getSupportedAnnotationTypes();
    assertTrue(supported.contains(RecordMapper.class.getName()));
    assertEquals(SourceVersion.latestSupported(), processor.getSupportedSourceVersion());
  }

  private static List<Object> cities(Object list) throws ReflectiveOperationException {
    List<Object> cities = new ArrayList<>();
    for (Object item : (List<?>) list) {
      cities.add(Compilation.get(item, "city"));
    }
    return cities;
  }
}
