package com.triageai.shared.paging;

/** Limits shared by every paginated list. */
public final class PageLimits {

  public static final String DEFAULT_SIZE = "20";
  public static final int MAX_SIZE = 100;

  /** Keeps the offset, page times size, far from the largest number the database driver accepts. */
  public static final int MAX_PAGE = 1_000_000;

  private PageLimits() {}
}
