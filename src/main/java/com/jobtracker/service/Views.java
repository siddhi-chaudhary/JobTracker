package com.jobtracker.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.stereotype.Component;

/** Turns entities into JSON maps and lets services attach joined fields (company, role ...). */
@Component
public class Views {
    private final ObjectMapper mapper;
    public Views(ObjectMapper mapper) { this.mapper = mapper; }

    @SuppressWarnings("unchecked")
    public Map<String, Object> of(Object entity, Object... extraKeyValues) {
        Map<String, Object> m = new LinkedHashMap<>(mapper.convertValue(entity, Map.class));
        for (int i = 0; i + 1 < extraKeyValues.length; i += 2) m.put((String) extraKeyValues[i], extraKeyValues[i + 1]);
        return m;
    }
}
