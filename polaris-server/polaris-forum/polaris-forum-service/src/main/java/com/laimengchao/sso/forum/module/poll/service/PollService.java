package com.laimengchao.sso.forum.module.poll.service;


import com.laimengchao.sso.forum.module.poll.dto.PollConfigResponse;
import com.laimengchao.sso.forum.module.poll.dto.PollConfigRequest;
import com.laimengchao.sso.forum.module.poll.dto.PollVoteRequest;
import com.laimengchao.sso.forum.module.poll.vo.PollVO;


public interface PollService {

    PollConfigResponse normalizeDraftConfig(PollConfigRequest source);

    PollConfigResponse validateForPublish(String kind, PollConfigRequest raw);

    void createPoll(long threadId, PollConfigResponse config);

    PollVO detail(long threadId, Long accountId);

    long vote(long threadId, PollVoteRequest body);
}
