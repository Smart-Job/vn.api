package org.backend.interview.service;

import org.backend.address.dto.request.AddressRequest;
import org.backend.address.entity.Address;
import org.backend.address.entity.Province;
import org.backend.address.entity.Ward;
import org.backend.application.entity.Application;
import org.backend.application.enums.ApplicationStatus;
import org.backend.company.entity.Company;
import org.backend.interview.entity.Interview;
import org.backend.interview.enums.InterviewStatus;
import org.backend.interview.enums.InterviewType;
import org.backend.post.entity.EmployerPost;
import org.backend.user.entity.User;

import java.time.Instant;

final class InterviewFixtures {
    static final User EMPLOYER = User.builder().id(4L).fullName("HR Lan").email("hr@mail.local").build();
    static final User CANDIDATE = User.builder().id(7L).fullName("Nguyen Van A").email("a@mail.local").build();

    private InterviewFixtures() {
    }

    static Application application(ApplicationStatus status) {
        EmployerPost post = EmployerPost.builder().id(1L).title("Java Developer").employer(EMPLOYER)
                .company(Company.builder().id(2L).name("Smart Co").build()).build();
        return Application.builder().id(15L).post(post).candidate(CANDIDATE).fullName("Nguyen Van A")
                .email("a@mail.local").phone("0912345678").status(status).version(3L).build();
    }

    static Interview interview(InterviewStatus status, InterviewType type, Instant scheduledAt) {
        return Interview.builder().id(31L).application(application(ApplicationStatus.INTERVIEW))
                .employer(EMPLOYER).candidate(CANDIDATE).roundNo(1).type(type).status(status)
                .scheduledAt(scheduledAt).durationMinutes(45).address(type == InterviewType.ONSITE ? office() : null)
                .version(2L).build();
    }

    static Address office() {
        Province province = Province.builder().code(1L).name("Thành phố Hà Nội").build();
        return Address.builder().id(9L).province(province)
                .ward(Ward.builder().code(4L).name("Phường Láng Hạ").province(province).build())
                .detailAddress("Office").build();
    }

    static AddressRequest officeRequest() {
        return AddressRequest.builder().provinceCode(1L).wardCode(4L).detailAddress("Office").build();
    }
}
