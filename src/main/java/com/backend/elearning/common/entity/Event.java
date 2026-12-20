package com.backend.elearning.common.entity;

import lombok.*;

import java.time.LocalDateTime;

@Setter
@Getter
@NoArgsConstructor
@AllArgsConstructor
@Data
public class Event {

    private Long id;

    private EventType type;

    private LocalDateTime createdAt;

}
