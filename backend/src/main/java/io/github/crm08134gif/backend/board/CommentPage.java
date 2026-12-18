package io.github.crm08134gif.backend.board;

import java.util.List;

// 댓글 한 페이지. nextCursor가 null이면 마지막 페이지다 (글 목록 PostPage와 같은 방식)
public record CommentPage(List<CommentView> comments, Long nextCursor) {}
