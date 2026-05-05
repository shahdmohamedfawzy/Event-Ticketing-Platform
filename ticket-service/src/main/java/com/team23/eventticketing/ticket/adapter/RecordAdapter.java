package com.team23.eventticketing.ticket.adapter;

public interface RecordAdapter<S, T> {
    T adapt(S source);
}
