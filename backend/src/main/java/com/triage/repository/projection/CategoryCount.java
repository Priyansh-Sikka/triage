package com.erdem.triage.repository.projection;

/** Lightweight projection for the category breakdown chart. */
public interface CategoryCount {
    String getCategory();

    long getCount();
}
