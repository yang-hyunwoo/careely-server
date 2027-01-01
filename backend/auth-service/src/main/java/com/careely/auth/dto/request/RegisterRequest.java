package com.careely.auth.dto.request;

import java.util.List;
import java.util.regex.Pattern;

import com.careely.auth.service.RegistrationCommand;
import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * 회원가입에 필요한 자격 증명과 동의 입력이다.
 */
@Schema(description = "회원가입 요청")
public record RegisterRequest(
        @NotBlank
        @Schema(description = "이메일 아이디. 양끝 공백 제거 후 최대 254자", example = "user@example.com",
                requiredMode = Schema.RequiredMode.REQUIRED)
        String email,
        @NotBlank
        @Size(min = 2, max = 20)
        @Schema(description = "기본 프로필 닉네임", example = "면접연습생", minLength = 2, maxLength = 20,
                requiredMode = Schema.RequiredMode.REQUIRED)
        String nickname,
        @NotBlank
        @Size(min = 8, max = 128)
        @jakarta.validation.constraints.Pattern(
                regexp = "(?s)\\A(?=.*[A-Za-z])(?=.*[0-9])(?=.*[\\p{P}\\p{S}]).*\\z",
                message = "{auth.signup.password.composition}")
        @Schema(description = "비밀번호. 영문·숫자·특수문자를 각각 하나 이상 포함",
                minLength = 8, maxLength = 128, accessMode = Schema.AccessMode.WRITE_ONLY,
                requiredMode = Schema.RequiredMode.REQUIRED)
        String password,
        @NotBlank
        @Size(min = 8, max = 128)
        @Schema(description = "비밀번호 확인", minLength = 8, maxLength = 128,
                accessMode = Schema.AccessMode.WRITE_ONLY, requiredMode = Schema.RequiredMode.REQUIRED)
        String passwordConfirmation,
        @NotEmpty
        @Size(max = 5)
        @ArraySchema(maxItems = 5, arraySchema = @Schema(
                description = "연령 확인·이용약관·개인정보처리방침·개인정보 수집 및 이용 동의 필수, 마케팅 선택",
                requiredMode = Schema.RequiredMode.REQUIRED))
        List<@NotNull @Valid ConsentRequest> consents
) {
    // Match JavaScript String.trim(), including NBSP and the byte order mark.
    private static final String SIGNUP_WHITESPACE = "[\\s\\p{Zs}\\u2028\\u2029\\uFEFF]";
    private static final Pattern NICKNAME_EDGES =
            Pattern.compile("\\A" + SIGNUP_WHITESPACE + "+|" + SIGNUP_WHITESPACE + "+\\z");

    public RegisterRequest {
        if (nickname != null) {
            nickname = NICKNAME_EDGES.matcher(nickname).replaceAll("");
        }
    }

    public RegistrationCommand toCommand() {
        return new RegistrationCommand(email, nickname, password, passwordConfirmation,
                consents.stream().map(ConsentRequest::toAgreement).toList());
    }

    @Override
    public String toString() {
        return "RegisterRequest[REDACTED]";
    }
}
