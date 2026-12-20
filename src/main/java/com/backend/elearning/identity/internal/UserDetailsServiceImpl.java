package com.backend.elearning.identity.internal;
import com.backend.elearning.common.exception.ApplicationException;
import com.backend.elearning.common.exception.ErrorCode;

import com.backend.elearning.identity.model.Student;
import com.backend.elearning.identity.internal.StudentRepository;
import com.backend.elearning.identity.model.User;
import com.backend.elearning.identity.internal.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

import java.util.Optional;

@Service
@RequiredArgsConstructor
public class UserDetailsServiceImpl implements UserDetailsService {

    private final UserRepository userRepository;

    private final StudentRepository studentRepository;

    @Override
    public UserDetails loadUserByUsername(String username) throws UsernameNotFoundException {
        Optional<User> user = userRepository.findByEmail(username);
        if (user.isPresent()) {
            return user.get();
        }
        Optional<Student> student = studentRepository.findByEmail(username);
        return student.orElseThrow(() -> new ApplicationException(ErrorCode.BAD_REQUEST));
    }
}
