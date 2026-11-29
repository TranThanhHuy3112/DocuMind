package com.example.appdt.repository;

import android.content.Context;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import com.example.appdt.model.CommentModel;
import com.example.appdt.model.PostAttachment;
import com.example.appdt.model.PostCategory;
import com.example.appdt.model.PostModel;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

public final class CommunityRepository {
    public static final String LOCAL_USER_ID = "local-user";
    public static final int MAX_TITLE = 120;
    public static final int MAX_CONTENT = 2000;
    public static final int MAX_COMMENT = 500;
    private static final CommunityRepository INSTANCE = new CommunityRepository();

    private final MutableLiveData<List<PostModel>> posts =
            new MutableLiveData<>(initialPosts());
    private final MutableLiveData<String> error = new MutableLiveData<>();
    private LocalDataStore localData;
    private CloudCommunityStore cloud;
    private volatile boolean loading;
    private int activeListeners;
    private long listenerEpoch;
    private String activeUid;

    private CommunityRepository() { }

    public static CommunityRepository getInstance() { return INSTANCE; }
    public LiveData<List<PostModel>> getPosts() { return posts; }
    public LiveData<String> getError() { return error; }
    public void clearError() { error.setValue(null); }
    public synchronized boolean isLoading() { return loading; }

    public synchronized void initialize(Context context, String uid) {
        if (uid.equals(activeUid)) return;
        if (cloud != null) cloud.close();
        cloud = null;
        activeListeners = 0;
        listenerEpoch++;
        activeUid = uid;
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (!AuthRepository.usesLocalTestStore() && user != null
                && uid.equals(user.getUid()) && user.isEmailVerified()) {
            localData = null;
            loading = false;
            posts.setValue(Collections.emptyList());
            cloud = new CloudCommunityStore(uid, message -> {
                if (!uid.equals(activeUid)) return;
                loading = false;
                error.setValue(message);
                posts.setValue(posts.getValue());
            });
        } else {
            localData = LocalDataStore.forAccount(context, uid);
            loading = false;
            List<PostModel> saved = localData.loadPosts();
            posts.setValue(saved == null ? initialPosts() : saved);
        }
    }

    public synchronized boolean supportsSharedAttachments() { return cloud == null; }
    public synchronized String voterId() { return cloud == null ? LOCAL_USER_ID : activeUid; }

    public synchronized void startListening() {
        if (cloud == null) return;
        activeListeners++;
        if (activeListeners > 1) return;
        loading = true;
        String uid = activeUid;
        long epoch = ++listenerEpoch;
        cloud.observe(incoming -> {
            if (!uid.equals(activeUid) || activeListeners <= 0 || epoch != listenerEpoch) return;
            loading = false;
            posts.setValue(incoming);
        });
    }

    public synchronized void stopListening() {
        if (activeListeners <= 0) return;
        activeListeners--;
        if (activeListeners > 0) return;
        if (cloud != null) cloud.close();
        listenerEpoch++;
        loading = false;
    }

    public synchronized void clearSession() {
        if (cloud != null) cloud.close();
        cloud = null;
        activeListeners = 0;
        listenerEpoch++;
        loading = false;
        activeUid = null;
        posts.setValue(Collections.emptyList());
    }

    public synchronized PostModel addPost(String title, PostCategory category, String content,
                                          PostAttachment attachment) {
        String cleanTitle = title == null ? "" : title.trim();
        String cleanContent = content == null ? "" : content.trim();
        if (cleanTitle.isEmpty() || cleanTitle.length() > MAX_TITLE
                || cleanContent.isEmpty() || cleanContent.length() > MAX_CONTENT
                || category == null) return null;
        if (cloud != null && attachment != null) return null;
        String authorName = "Bạn";
        if (cloud != null) {
            FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
            String display = user == null || user.getDisplayName() == null
                    ? "" : user.getDisplayName().trim();
            if (user == null || display.isEmpty()) {
                error.setValue("Không thể đăng bài. Vui lòng kiểm tra tài khoản.");
                return null;
            }
            authorName = display;
        }
        String id = cloud == null ? UUID.randomUUID().toString()
                : activeUid + "_" + UUID.randomUUID();
        PostModel post = new PostModel(id, cleanTitle, category,
                authorName, System.currentTimeMillis(), cleanContent, attachment,
                Collections.emptyList(), Collections.emptySet(), true);
        List<PostModel> current = posts.getValue();
        List<PostModel> updated = new ArrayList<>();
        updated.add(post);
        if (current != null) updated.addAll(current);
        posts.setValue(Collections.unmodifiableList(updated));
        savePosts(updated);
        if (cloud != null) {
            long epoch = listenerEpoch;
            cloud.add(post, () -> rollbackAdd(epoch, id));
        }
        return post;
    }

    public synchronized boolean addComment(String postId, String content) {
        String cleanContent = content == null ? "" : content.trim();
        if (cleanContent.isEmpty() || cleanContent.length() > MAX_COMMENT) return false;
        String authorName = "Bạn";
        if (cloud != null) {
            FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
            String display = user == null || user.getDisplayName() == null
                    ? "" : user.getDisplayName().trim();
            if (user == null || display.isEmpty()) {
                error.setValue("Không thể gửi bình luận. Vui lòng kiểm tra tài khoản.");
                return false;
            }
            authorName = display;
        }
        CommentModel comment = new CommentModel(UUID.randomUUID().toString(), authorName,
                cleanContent, System.currentTimeMillis());
        boolean added = replace(postId, post -> post.withComment(comment));
        if (added && cloud != null) {
            long epoch = listenerEpoch;
            cloud.comment(postId, comment, () -> rollbackComment(epoch, postId, comment.getId()));
        }
        return added;
    }

    public synchronized boolean markHelpful(String postId, String userId) {
        if (userId == null || userId.trim().isEmpty() || userId.length() > 128) return false;
        if (cloud != null && !activeUid.equals(userId)) return false;
        boolean added = replace(postId, post -> post.hasVoted(userId) ? null
                : post.withHelpfulVote(userId));
        if (added && cloud != null) {
            long epoch = listenerEpoch;
            cloud.vote(postId, () -> rollbackVote(epoch, postId, userId));
        }
        return added;
    }

    public synchronized boolean removePost(String postId) {
        if (cloud != null && (activeUid == null || !postId.startsWith(activeUid + "_"))) return false;
        List<PostModel> current = posts.getValue();
        if (current == null) return false;
        PostModel removedPost = null;
        int removedIndex = -1;
        List<PostModel> updated = new ArrayList<>(current.size());
        for (int i = 0; i < current.size(); i++) {
            PostModel item = current.get(i);
            if (removedPost == null && item.getId().equals(postId)) {
                removedPost = item;
                removedIndex = i;
            } else {
                updated.add(item);
            }
        }
        if (removedPost != null) {
            posts.setValue(Collections.unmodifiableList(updated));
            savePosts(updated);
            if (cloud != null) {
                long epoch = listenerEpoch;
                final PostModel restore = removedPost;
                final int restoreAt = removedIndex;
                cloud.delete(postId, () -> rollbackDelete(epoch, restore, restoreAt));
            }
            return true;
        }
        return false;
    }

    private void rollbackAdd(long epoch, String postId) {
        com.example.appdt.utils.AppExecutors.postMain(() -> {
            synchronized (this) {
                if (cloud == null || epoch != listenerEpoch) return;
                List<PostModel> current = posts.getValue();
                if (current == null) return;
                List<PostModel> updated = new ArrayList<>(current);
                if (updated.removeIf(post -> post.getId().equals(postId))) {
                    posts.setValue(Collections.unmodifiableList(updated));
                }
            }
        });
    }

    private void rollbackComment(long epoch, String postId, String commentId) {
        mutateAsyncRollback(epoch, postId, post -> post.withoutComment(commentId));
    }

    private void rollbackVote(long epoch, String postId, String userId) {
        mutateAsyncRollback(epoch, postId, post -> post.withoutHelpfulVote(userId));
    }

    private void rollbackDelete(long epoch, PostModel post, int originalIndex) {
        com.example.appdt.utils.AppExecutors.postMain(() -> {
            synchronized (this) {
                if (cloud == null || epoch != listenerEpoch) return;
                List<PostModel> current = posts.getValue();
                if (current == null) return;
                for (PostModel existing : current) {
                    if (existing.getId().equals(post.getId())) return;
                }
                List<PostModel> updated = new ArrayList<>(current);
                int index = Math.max(0, Math.min(originalIndex, updated.size()));
                updated.add(index, post);
                posts.setValue(Collections.unmodifiableList(updated));
            }
        });
    }

    private void mutateAsyncRollback(long epoch, String postId,
                                     java.util.function.UnaryOperator<PostModel> change) {
        com.example.appdt.utils.AppExecutors.postMain(() -> {
            synchronized (this) {
                if (cloud == null || epoch != listenerEpoch) return;
                List<PostModel> current = posts.getValue();
                if (current == null) return;
                for (int i = 0; i < current.size(); i++) {
                    PostModel existing = current.get(i);
                    if (!existing.getId().equals(postId)) continue;
                    PostModel next = change.apply(existing);
                    if (next == null || next == existing) return;
                    List<PostModel> updated = new ArrayList<>(current);
                    updated.set(i, next);
                    posts.setValue(Collections.unmodifiableList(updated));
                    return;
                }
            }
        });
    }

    private boolean replace(String postId, java.util.function.UnaryOperator<PostModel> change) {
        List<PostModel> current = posts.getValue();
        if (current == null) return false;
        for (int index = 0; index < current.size(); index++) {
            PostModel existing = current.get(index);
            if (!existing.getId().equals(postId)) continue;
            PostModel replacement = change.apply(existing);
            if (replacement == null) return false;
            List<PostModel> updated = new ArrayList<>(current);
            updated.set(index, replacement);
            posts.setValue(Collections.unmodifiableList(updated));
            savePosts(updated);
            return true;
        }
        return false;
    }

    private void savePosts(List<PostModel> current) {
        if (cloud == null && localData != null) localData.savePosts(current);
    }

    private static List<PostModel> initialPosts() {
        long now = System.currentTimeMillis();
        List<PostModel> samples = new ArrayList<>();
        samples.add(new PostModel("sample-welcome", "Bắt đầu trao đổi cùng DocuMind",
                PostCategory.STUDY, "DocuMind · Bài mẫu", now - 3_600_000L,
                "Đăng câu hỏi hoặc chia sẻ cách bạn đọc và phân tích tài liệu. "
                        + "Các bài trong bản thử được giữ trong phiên trên thiết bị của bạn.", null,
                Collections.singletonList(new CommentModel("sample-comment", "DocuMind",
                        "Bạn có thể viết bình luận trực tiếp dưới mỗi bài đăng.",
                        now - 3_000_000L)), Collections.emptySet(), false));
        samples.add(new PostModel("sample-csv", "Bạn thường kiểm tra dữ liệu CSV thế nào?",
                PostCategory.DATA, "DocuMind · Bài mẫu", now - 7_200_000L,
                "Chia sẻ một bước làm sạch dữ liệu giúp bạn tránh đọc sai biểu đồ hoặc số liệu.",
                null, Collections.emptyList(), Collections.emptySet(), false));
        return Collections.unmodifiableList(samples);
    }
}
