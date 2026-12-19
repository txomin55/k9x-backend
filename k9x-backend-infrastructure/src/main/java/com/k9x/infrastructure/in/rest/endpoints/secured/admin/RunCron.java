package com.k9x.infrastructure.in.rest.endpoints.secured.admin;

import com.k9x.application.crons.exceptions.CronAlreadyRunningException;
import com.k9x.application.crons.use_case.RunCronServiceCase;
import com.k9x.application.crons.use_case.command.CronJob;
import com.k9x.application.crons.use_case.dto.CronRunDTO;
import com.k9x.application.users.use_case.dto.UserInfoDTO;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Runs a scheduled job by hand, in the background, and reports how the run goes:
 * <ul>
 *   <li>{@code POST /secured/admin/crons?cron=snapshots|dog-rank-history}: 202
 *       {@code {"cron", "run", "state": "running"}} at once. 409 {@code {"error": "already running", "run"}} when
 *       that cron is still running; an unknown {@code cron} is a 400 that lists the valid ones.</li>
 *   <li>{@code GET /secured/admin/crons/{run}}: {@code {"cron", "run", "state": "running"|"done"|"failed",
 *       "written", "error", "started", "ended"}} (epoch ms; {@code null} what does not apply yet), 404 for an
 *       unknown run.</li>
 * </ul>
 * Under {@code /secured/} so the {@code Auth} filter demands a token; the service case then answers 403 to anybody
 * but the support account.
 *
 * <p>Hand-written like {@code Refresh}: it is an operator tool, not part of the public contract, so it is not in
 * the OAS definition.
 */
@RestController
public class RunCron {

    private final RunCronServiceCase runCronServiceCase;
    private final UserInfoDTO userDetails;

    public RunCron(RunCronServiceCase runCronServiceCase, UserInfoDTO userDetails) {
        this.runCronServiceCase = runCronServiceCase;
        this.userDetails = userDetails;
    }

    @PostMapping("/secured/admin/crons")
    public ResponseEntity<Map<String, Object>> runCron(@RequestParam("cron") String cron) {
        return CronJob.fromParam(cron)
                .map(this::start)
                .orElseGet(() -> ResponseEntity.badRequest().body(Map.of(
                        "error", "unknown cron '" + cron + "'",
                        "valid", Arrays.stream(CronJob.values()).map(CronJob::param).toList())));
    }

    @GetMapping("/secured/admin/crons/{run}")
    public ResponseEntity<Map<String, Object>> getCronRun(@PathVariable("run") String run) {
        return ResponseEntity.ok(body(runCronServiceCase.getRun(run, userDetails.getEmail())));
    }

    private ResponseEntity<Map<String, Object>> start(CronJob job) {
        try {
            CronRunDTO run = runCronServiceCase.start(job, userDetails.getEmail());
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("cron", job.param());
            body.put("run", run.run());
            body.put("state", run.state().param());
            return ResponseEntity.status(HttpStatus.ACCEPTED).body(body);
        } catch (CronAlreadyRunningException e) {
            return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("error", "already running", "run", e.getRun()));
        }
    }

    /**
     * A {@code LinkedHashMap}, not {@code Map.of}: {@code written}, {@code error} and {@code ended} go out as
     * {@code null} while they do not apply.
     */
    static Map<String, Object> body(CronRunDTO run) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("cron", run.cron().param());
        body.put("run", run.run());
        body.put("state", run.state().param());
        body.put("written", run.written());
        body.put("error", run.error());
        body.put("started", run.started());
        body.put("ended", run.ended());
        return body;
    }
}
