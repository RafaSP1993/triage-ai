package com.triageai.incident;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.stream.Stream;
import org.springframework.data.jpa.domain.Specification;

/** The conditions of the incident list, as parts of one query. */
final class IncidentSpecifications {

  private static final char ESCAPE = '\\';

  private IncidentSpecifications() {}

  static Specification<IncidentEntity> reportedBy(UUID accountId) {
    return (incident, query, builder) -> builder.equal(incident.get("reporterId"), accountId);
  }

  static Specification<IncidentEntity> matching(IncidentFilter filter) {
    Stream<Specification<IncidentEntity>> values =
        Stream.of(
            anyOf("status", filter.status()),
            anyOf("type", filter.type()),
            anyOf("component", filter.component()),
            anyOf("priority", filter.priority()),
            anyOf("source", filter.source()));
    Stream<Specification<IncidentEntity>> words =
        Arrays.stream(filter.text().split("\\s+"))
            .filter(word -> !word.isEmpty())
            .map(IncidentSpecifications::containsWord);
    return Specification.allOf(Stream.concat(values, words).toList());
  }

  private static Specification<IncidentEntity> anyOf(String attribute, List<?> values) {
    return values.isEmpty()
        ? Specification.unrestricted()
        : (incident, query, builder) -> incident.get(attribute).in(values);
  }

  private static Specification<IncidentEntity> containsWord(String word) {
    String pattern = "%" + escape(word.toLowerCase(Locale.ROOT)) + "%";
    return (incident, query, builder) ->
        builder.or(
            builder.like(builder.lower(incident.get("title")), pattern, ESCAPE),
            builder.like(builder.lower(incident.get("description")), pattern, ESCAPE));
  }

  /** Makes the wildcards of the {@code like} operator match themselves. */
  private static String escape(String word) {
    return word.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
  }
}
