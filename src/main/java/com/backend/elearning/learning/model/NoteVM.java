package com.backend.elearning.learning.model;

import com.backend.elearning.course.model.Lecture;

public record NoteVM(Long id, String content, String second, Long lectureId, String lectureTitle) {
    public static NoteVM fromModel(Note note) {
        Lecture lecture = note.getLecture();
        return new NoteVM(
                note.getId(), note.getContent(), String.valueOf(note.getTime()), lecture.getId(), lecture.getTitle());
    }
}
