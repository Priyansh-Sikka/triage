package com.triage.repository.projection;

/** Lightweight projection for the channel-mix chart. */
public interface ChannelCount {
    String getChannel();

    long getCount();
}
