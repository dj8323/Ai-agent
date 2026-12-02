package com.telemune.smartai.web;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.turbo.TurboFilter;
import ch.qos.logback.core.spi.FilterReply;
import org.slf4j.MDC;
import org.slf4j.Marker;

/**
 * Keeps the SuperAdmin's live log viewer from filling the log it is watching: while ApiFilter handles a GET /api/super/logs
 * (MDC quiet=1), only WARN and ERROR lines are written. Registered in logback-spring.xml.
 */
public class QuietFilter extends TurboFilter {
  @Override
  public FilterReply decide(Marker marker, Logger logger, Level level, String format, Object[] params, Throwable t) {
    return "1".equals(MDC.get("quiet")) && level != null && !level.isGreaterOrEqual(Level.WARN) ? FilterReply.DENY : FilterReply.NEUTRAL;
  }
}
