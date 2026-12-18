package io.github.crm08134gif.backend.board;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;


public interface CommentRepository extends JpaRepository<Comment, Long> {

    // 글 본문 아래 댓글 한 페이지. 오래된 것부터, after보다 큰 id만 (커서 방식)
    // 인덱스 comment_post_idx (post_id, id)를 그대로 따라 읽으므로 몇 번째 페이지든 읽는 양이 같다
    @Query("""
            select c from Comment c
            join fetch c.author
            where c.post.id = :postId and c.deletedAt is null and c.id > :after
            order by c.id
            """)
    List<Comment> findPage(long postId, long after, Limit limit);

    // 화면의 "댓글 N". 같은 인덱스만 읽는다
    long countByPost_IdAndDeletedAtIsNull(long postId);

    long countByAuthor_IdAndCreatedAtAfter(Long authorId, Instant after);

    // 신고·관리자 처리 때 대상 행을 잠근다. 두 사람이 동시에 신고해도 한 줄로 서서 "2명"을 정확히 센다
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from Comment c where c.id = :id")
    Optional<Comment> findForUpdate(long id);
}
