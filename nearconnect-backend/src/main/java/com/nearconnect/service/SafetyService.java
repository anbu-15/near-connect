package com.nearconnect.service;

import com.nearconnect.domain.UserBlockEntity;
import com.nearconnect.domain.UserBlockId;
import com.nearconnect.domain.UserEntity;
import com.nearconnect.domain.UserReportEntity;
import com.nearconnect.dto.SafetyDtos;
import com.nearconnect.exception.ApiException;
import com.nearconnect.repository.ConnectionRequestRepository;
import com.nearconnect.repository.UserBlockRepository;
import com.nearconnect.repository.UserReportRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
public class SafetyService {

    private final UserService userService;
    private final UserBlockRepository blockRepository;
    private final UserReportRepository reportRepository;
    private final ConnectionRequestRepository connectionRequestRepository;
    private final RealtimeEventService realtimeService;

    public SafetyService(
            UserService userService,
            UserBlockRepository blockRepository,
            UserReportRepository reportRepository,
            ConnectionRequestRepository connectionRequestRepository,
            RealtimeEventService realtimeService
    ) {
        this.userService = userService;
        this.blockRepository = blockRepository;
        this.reportRepository = reportRepository;
        this.connectionRequestRepository = connectionRequestRepository;
        this.realtimeService = realtimeService;
    }

    @Transactional
    public void blockUser(UUID blockerId, UUID targetUserId) {
        if (blockerId.equals(targetUserId)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "SELF_BLOCK", "Cannot block yourself");
        }
        UserEntity blocker = userService.getRequiredUser(blockerId);
        UserEntity blocked = userService.getRequiredUser(targetUserId);

        UserBlockId id = new UserBlockId(blockerId, targetUserId);
        if (!blockRepository.existsById(id)) {
            UserBlockEntity block = new UserBlockEntity();
            block.setId(id);
            block.setBlocker(blocker);
            block.setBlocked(blocked);
            blockRepository.save(block);
        }
        connectionRequestRepository.cancelAllBetween(blockerId, targetUserId, Instant.now());
        realtimeService.sendEvent(targetUserId, "SAFETY_UPDATED", java.util.Map.of("reason", "blocked"));
    }

    @Transactional
    public void unblockUser(UUID blockerId, UUID targetUserId) {
        blockRepository.deleteById(new UserBlockId(blockerId, targetUserId));
    }

    @Transactional(readOnly = true)
    public SafetyDtos.BlockedUsersResponse getBlockedUsers(UUID blockerId) {
        List<SafetyDtos.BlockedUserDto> items = blockRepository.findByBlockerIdWithBlockedUser(blockerId)
                .stream()
                .map(b -> new SafetyDtos.BlockedUserDto(
                        b.getBlocked().getId(),
                        b.getBlocked().getDisplayName(),
                        b.getCreatedAt()
                ))
                .toList();
        return new SafetyDtos.BlockedUsersResponse(items);
    }

    @Transactional
    public void reportUser(UUID reporterId, SafetyDtos.ReportUserRequest request) {
        if (reporterId.equals(request.reportedUserId())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "SELF_REPORT", "Cannot report yourself");
        }
        UserEntity reporter = userService.getRequiredUser(reporterId);
        UserEntity reported = userService.getRequiredUser(request.reportedUserId());

        UserReportEntity report = new UserReportEntity();
        report.setReporter(reporter);
        report.setReportedUser(reported);
        report.setReason(request.reason().trim());
        report.setDetails(request.details() == null ? null : request.details().trim());
        reportRepository.save(report);
    }
}
