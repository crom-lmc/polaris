package com.laimengchao.sso.forum.module.reward.controller;

import com.laimengchao.sso.common.R;
import com.laimengchao.sso.common.security.PermissionCodes;
import com.laimengchao.sso.forum.module.forum.entity.ForumExchange;
import com.laimengchao.sso.forum.module.reward.service.RewardService;
import com.laimengchao.sso.forum.module.reward.vo.ActivityItemVO;
import com.laimengchao.sso.forum.module.reward.vo.GiftExchangeVO;
import com.laimengchao.sso.forum.module.reward.vo.LotteryDrawVO;
import com.laimengchao.sso.forum.module.reward.vo.RewardSummaryVO;
import com.laimengchao.sso.forum.security.Permit;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/forum")
@RequiredArgsConstructor
public class RewardController {

    private final RewardService rewardService;

    @GetMapping("/points/summary")
    public R<RewardSummaryVO> summary() {
        return R.ok(rewardService.summary());
    }

    @PostMapping("/points/checkin")
    @Permit(value = PermissionCodes.FORUM_CHECKIN, app = PermissionCodes.APP_FORUM)
    public R<RewardSummaryVO> checkin() {
        return R.ok(rewardService.checkin());
    }

    @PostMapping("/lottery/draw")
    @Permit(value = PermissionCodes.FORUM_LOTTERY_DRAW, app = PermissionCodes.APP_FORUM)
    public R<LotteryDrawVO> draw() {
        return R.ok(rewardService.draw());
    }

    @PostMapping("/gifts/{id}/exchange")
    @Permit(value = PermissionCodes.FORUM_GIFT_REDEEM, app = PermissionCodes.APP_FORUM)
    public R<GiftExchangeVO> exchange(@PathVariable long id) {
        return R.ok(rewardService.exchange(id));
    }

    @GetMapping("/exchanges")
    public R<List<ForumExchange>> exchanges() {
        return R.ok(rewardService.exchanges());
    }

    @GetMapping("/experience-logs")
    public R<List<ActivityItemVO>> experienceLogs() {
        return R.ok(rewardService.experienceLogs());
    }

    @GetMapping("/likes/by-me")
    public R<List<ActivityItemVO>> likedByMe() {
        return R.ok(rewardService.likedByMe());
    }

    @GetMapping("/likes/to-me")
    public R<List<ActivityItemVO>> likedMe() {
        return R.ok(rewardService.likedMe());
    }

    @GetMapping("/checkin-logs")
    public R<List<ActivityItemVO>> checkinLogs() {
        return R.ok(rewardService.checkinLogs());
    }
}
