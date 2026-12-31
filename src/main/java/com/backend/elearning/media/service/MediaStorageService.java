package com.backend.elearning.media.service;

import com.backend.elearning.media.model.MediaStorageSettings;
import com.backend.elearning.media.model.MediaStorageVM;

/** The limits that admins set. The default limits apply until they are saved for the first time. */
public interface MediaStorageService {

    MediaStorageSettings getSettings();

    MediaStorageVM getStorage();

    MediaStorageVM changeSettings(MediaStorageSettings settings);
}
