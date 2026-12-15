package com.k9x.application.judges.use_case;

import com.k9x.application.judges.port.GetJudgeListPersistencePort;
import com.k9x.application.judges.use_case.dto.JudgeDTO;
import com.k9x.application.utils.auth.AuthAssertions;

import java.util.List;
import java.util.regex.Pattern;

/**
 * The judges an organizer can pick from. The anonymous slots the imports create for sources that do not name
 * their judges ({@code UNKNOWN_1}, {@code UNKNOWN_2}...) are left out for everyone but the support account,
 * which owns those imports: to anyone else they are not judges they could assign.
 */
public class GetJudgeListServiceCase {

    static final String SUPPORT_EMAIL = "k9x.support@gmail.com";
    private static final Pattern UNKNOWN_JUDGE = Pattern.compile("^UNKNOWN(?:_\\d+)?$", Pattern.CASE_INSENSITIVE);

    private final GetJudgeListPersistencePort getJudgeListPersistencePort;

    public GetJudgeListServiceCase(GetJudgeListPersistencePort getJudgeListPersistencePort) {
        this.getJudgeListPersistencePort = getJudgeListPersistencePort;
    }

    public List<JudgeDTO> getJudges(String userId, boolean organizer, boolean created, String country) {
        AuthAssertions.assertOrganizer(organizer, userId);
        String creator = created ? userId : null;
        boolean support = SUPPORT_EMAIL.equalsIgnoreCase(userId);
        return getJudgeListPersistencePort.getJudges(creator, blankToNull(country)).stream()
                .filter(judge -> support || !isUnknownJudge(judge.getId()))
                .map(judge -> new JudgeDTO(judge.getId(), judge.getName(), judge.getCountry()))
                .toList();
    }

    private boolean isUnknownJudge(String id) {
        return id != null && UNKNOWN_JUDGE.matcher(id).matches();
    }

    private String blankToNull(String country) {
        return country == null || country.isBlank() ? null : country;
    }
}
