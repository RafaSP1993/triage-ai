package com.triageai.incident;

import java.util.UUID;

/** The text of an incident that describes its problem. */
public record IncidentText(UUID id, String title, String description) {

  /**
   * Returns the start of the description, or all of it if it is short. Never cuts a character in
   * two, so the result can be one shorter than the limit.
   */
  public String startOfDescription(int limit) {
    if (description.length() <= limit) {
      return description;
    }
    boolean splitsCharacter = Character.isHighSurrogate(description.charAt(limit - 1));
    return description.substring(0, splitsCharacter ? limit - 1 : limit);
  }

  /** Keeps the text out of logs. */
  @Override
  public String toString() {
    return "IncidentText[id=" + id + "]";
  }
}
