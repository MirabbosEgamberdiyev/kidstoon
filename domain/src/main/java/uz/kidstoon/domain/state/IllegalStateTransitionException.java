package uz.kidstoon.domain.state;

import uz.kidstoon.common.enums.JobStatus;

import java.util.UUID;

public class IllegalStateTransitionException extends RuntimeException {

    private final UUID jobId;
    private final JobStatus fromStatus;
    private final JobStatus toStatus;

    public IllegalStateTransitionException(UUID jobId, JobStatus fromStatus, JobStatus toStatus) {
        super(String.format("Job %s cannot transition from %s to %s", jobId, fromStatus, toStatus));
        this.jobId = jobId;
        this.fromStatus = fromStatus;
        this.toStatus = toStatus;
    }

    public UUID getJobId() {
        return jobId;
    }

    public JobStatus getFromStatus() {
        return fromStatus;
    }

    public JobStatus getToStatus() {
        return toStatus;
    }
}
