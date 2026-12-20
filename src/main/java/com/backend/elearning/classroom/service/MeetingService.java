package com.backend.elearning.classroom.service;
import com.backend.elearning.classroom.model.MeetingPostVM;
import com.backend.elearning.classroom.model.MeetingVM;

public interface MeetingService {

    MeetingVM create(MeetingPostVM meetingPostVM);

    MeetingVM update(MeetingPostVM meetingPostVM, Long meetingId);

    void delete(Long meetingId);

}
