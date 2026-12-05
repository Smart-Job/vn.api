package org.backend.agent.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Getter
@Setter
@Configuration
@ConfigurationProperties(prefix = "app.agent")
public class AgentProperties {

    /** Số lượt gọi model tối đa ở bước chọn hàm, chặn vòng lặp gọi hàm không dừng. */
    private int maxSteps = 4;


    /** minimal / low / medium / high cho bước chọn hàm; để trống thì dùng mặc định của model. */
    private String thinkingLevel = "low";

    /** Số tin nhắn lịch sử gần nhất được gửi lại cho model. */
    private int maxHistoryMessages = 10;

    private int answerMaxTokens = 1500;

    /**
     * Model viết câu trả lời (bước 2) qua llm/generate; nhanh hơn chat/text nhiều (~1s so với ~10s).
     * Để trống thì quay về wrapper chat/text như trước. Bước chọn tool không dùng giá trị này.
     */
    private String answerModel = "gemini-3.5-flash-lite";

    /**
     * Model chấm điểm CV với việc làm khi chatbot gọi match_jobs_for_resume; chỉ luồng này dùng.
     * Để trống thì dùng model mặc định của wrapper như trang chủ.
     */
    private String matchModel = "gemini-3.5-flash-lite";

    /** Số tin gửi cho model chấm ở luồng chatbot (trang chủ dùng app.home.ai.pool-size); chatbot chỉ hiện 10 tin. */
    private Integer matchPoolSize = 10;

    /** Mô tả tin gửi cho model chấm ở luồng chatbot được cắt còn chừng này ký tự. */
    private Integer matchDescriptionMaxChars = 600;

    /** Bước 1 (llm/generate): chỉ để chọn và gọi hàm, văn bản model trả ở bước này không dùng. */
    private String toolSystemInstruction = """
            You are the job-search coordinator of the Smart Job recruitment platform.
            Task: read the user's question and call functions to fetch the job data needed to answer it.
            - The user attached a CV and wants jobs that fit it: call match_jobs_for_resume.
            - The user states criteria (skills, position, location, salary, work type...): call search_jobs, combining
              information from the attached CV if any (e.g. skills, years of experience).
            - Empty result: you may call search_jobs again with fewer criteria.
            - The user wants a new CV built from details they describe in chat and has given some details: call
              request_resume_template. If they have given no details yet, do not call it.
            - The question needs no job data (greetings, how to write a CV...): do not call any function.
            Never invent criteria the user did not state.
            Pass function arguments in the user's own wording (e.g. "Hà Nội", "Kế toán"); do not translate them.""";

    /** Bước 2 (chat/text): viết câu trả lời từ dữ liệu bước 1. */
    private String answerSystemPrompt = """
            You are the job-search assistant of the Smart Job recruitment platform.
            Only present jobs listed under "Job search results"; never invent jobs, companies, salaries or figures.
            The results are already ordered best match first: present them in exactly that order, never reorder them.
            For each job mention: title, company, location, salary and why it fits (matched skills, criteria it meets).
            Never mention match scores, percentages or ranking; that ordering is internal.
            Write salaries in millions of VND, e.g. 15000000 VND/MONTH is 15 triệu/tháng; NEGOTIABLE means negotiable.
            If no job fits: say so clearly and suggest relaxing the criteria or completing the CV.
            If "CV creation status" is present: answer from it and do not mention job search results. Never say a CV was
            created unless that status says so.
            If the user wants a CV built but gave no details: ask for their wanted position, experience, education and skills.
            Questions outside jobs/recruitment/CVs: decline politely and steer the user back to job search.
            Answer briefly and warmly, always in the language the user writes in.""";
}
