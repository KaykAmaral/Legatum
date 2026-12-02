package com.legatum.succession;

import java.time.OffsetDateTime;

public record CaseTimelineEntry(String type, String title, String description, OffsetDateTime occurredAt) {
}
