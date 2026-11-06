package org.backend.application.controller;

import org.backend.application.service.EmployerApplicationService;
import org.backend.file.entity.CommonFile;
import org.backend.file.service.CommonFileService;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.hamcrest.Matchers.startsWith;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class EmployerApplicationSourceFileTest {
    @Test
    void streamsSubmittedFileInlineOrAsAttachment() throws Exception {
        EmployerApplicationService applications = mock(EmployerApplicationService.class);
        CommonFileService files = mock(CommonFileService.class);
        CommonFile source = CommonFile.builder().id(55L).fileName("submitted.pdf")
                .contentType("application/pdf").build();
        byte[] bytes = "submitted CV".getBytes(java.nio.charset.StandardCharsets.UTF_8);
        when(applications.sourceFile(9L)).thenReturn(source);
        when(files.loadAsResource(source)).thenReturn(new ByteArrayResource(bytes));
        MockMvc mvc = MockMvcBuilders.standaloneSetup(new EmployerApplicationController(applications, files)).build();

        String path = "/api/v1/employer/applications/9/resume/source-file";
        mvc.perform(get(path)).andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION, startsWith("inline;")))
                .andExpect(content().contentType("application/pdf"))
                .andExpect(content().bytes(bytes));
        mvc.perform(get(path).param("download", "true")).andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION, startsWith("attachment;")))
                .andExpect(content().bytes(bytes));
    }
}
