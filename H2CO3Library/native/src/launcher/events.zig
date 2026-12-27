//! Event queue + non-blocking CLOEXEC wakeup pipe + epoll (decoupled producer/consumer).
const std = @import("std");
const c = @import("c");
const common = @import("common");
const state = @import("state.zig");

const abi = common.abi;

fn makeNonblockCloexecPipe(fds: *[2]c_int) bool {
    if (c.pipe2(fds, c.O_NONBLOCK | c.O_CLOEXEC) == 0) return true;
    if (c.pipe(fds) != 0) return false;
    _ = c.fcntl(fds[0], c.F_SETFL, c.O_NONBLOCK);
    _ = c.fcntl(fds[1], c.F_SETFL, c.O_NONBLOCK);
    _ = c.fcntl(fds[0], c.F_SETFD, c.FD_CLOEXEC);
    _ = c.fcntl(fds[1], c.F_SETFD, c.FD_CLOEXEC);
    return true;
}

fn createEpollCloexec() c_int {
    const epfd = c.epoll_create1(c.EPOLL_CLOEXEC);
    if (epfd >= 0) return epfd;
    const ep2 = c.epoll_create(3);
    if (ep2 >= 0) _ = c.fcntl(ep2, c.F_SETFD, c.FD_CLOEXEC);
    return ep2;
}

fn clearQueueLocked(p: *abi.H2CO3LauncherInternal) void {
    while (p.event_queue.head) |node| {
        p.event_queue.head = node.next;
        c.free(node);
    }
    p.event_queue.head = null;
    p.event_queue.tail = null;
    p.event_queue.count = 0;
    p.event_queue.capacity = 0;
}

fn drainPipeLocked(p: *abi.H2CO3LauncherInternal) void {
    const rfd = p.event_pipe_fd[0];
    if (rfd < 0) return;
    var scratch: [128]u8 = undefined;
    while (true) {
        const n = c.read(rfd, &scratch, scratch.len);
        if (n <= 0) break; // nonblocking: 0 (EOF) or -1 EAGAIN/EINTR breaks cleanly
    }
}

fn wakePipeWriteNonblocking(wfd: c_int) void {
    if (wfd < 0) return;
    var byte: [1]u8 = .{'E'};
    _ = c.write(wfd, &byte, 1); // EAGAIN ignored: unread wakeup bytes already queued
}

pub fn setEventPipe() void {
    const p = state.ensureInit() orelse return;
    _ = c.pthread_mutex_lock(&p.event_queue_mutex);
    defer _ = c.pthread_mutex_unlock(&p.event_queue_mutex);

    if (p.has_event_pipe != 0) {
        // Idempotent: never leak old fds or re-init an in-use mutex.
        return;
    }

    var fds: [2]c_int = .{ -1, -1 };
    if (!makeNonblockCloexecPipe(&fds)) {
        common.log.logcat(common.log.ANDROID_LOG_ERROR, "H2CO3Launcher", "setEventPipe: pipe creation failed", .{});
        return;
    }
    const epfd = createEpollCloexec();
    if (epfd < 0) {
        _ = c.close(fds[0]);
        _ = c.close(fds[1]);
        common.log.logcat(common.log.ANDROID_LOG_ERROR, "H2CO3Launcher", "setEventPipe: epoll_create failed", .{});
        return;
    }

    var ev: c.struct_epoll_event = std.mem.zeroes(c.struct_epoll_event);
    ev.events = @intCast(c.EPOLLIN);
    ev.data = .{ .fd = fds[0] };
    if (c.epoll_ctl(epfd, c.EPOLL_CTL_ADD, fds[0], &ev) != 0) {
        _ = c.close(epfd);
        _ = c.close(fds[0]);
        _ = c.close(fds[1]);
        return;
    }

    clearQueueLocked(p);
    p.event_pipe_fd = fds;
    p.epoll_fd = epfd;
    p.has_event_pipe = 1;
}

pub fn pushEvent(time: c_longlong, event_type: c_int, p1: c_int, p2: c_int) void {
    const p = state.ensureInit() orelse return;

    var ev: abi.H2CO3LauncherEvent = std.mem.zeroes(abi.H2CO3LauncherEvent);
    ev.time = time;
    ev.type = event_type;
    switch (event_type) {
        abi.KeyChar => ev.keychar = p2,
        abi.MotionNotify => {
            ev.x = p1;
            ev.y = p2;
        },
        abi.ButtonPress, abi.ButtonRelease => ev.button = p1,
        abi.KeyPress, abi.KeyRelease => {
            ev.keycode = p1;
            ev.keychar = p2;
        },
        abi.ConfigureNotify => {
            ev.width = p1;
            ev.height = p2;
        },
        abi.H2CO3LauncherMessage => ev.message = p1,
        else => {},
    }

    // Allocate before acquiring the lock so lock is never held on allocation failure.
    const raw = c.malloc(@sizeOf(abi.QueueElement)) orelse return;
    const node: *abi.QueueElement = @ptrCast(@alignCast(raw));
    node.* = .{ .next = null, .event = ev };

    _ = c.pthread_mutex_lock(&p.event_queue_mutex);
    if (p.has_event_pipe == 0) {
        _ = c.pthread_mutex_unlock(&p.event_queue_mutex);
        c.free(raw);
        return;
    }

    if (p.event_queue.tail) |tail| {
        tail.next = node;
    } else {
        p.event_queue.head = node;
    }
    p.event_queue.tail = node;
    p.event_queue.count += 1;
    if (p.event_queue.count > p.event_queue.capacity) p.event_queue.capacity = p.event_queue.count;
    const wfd = p.event_pipe_fd[1];
    _ = c.pthread_mutex_unlock(&p.event_queue_mutex);

    // Non-blocking 1-byte write AFTER releasing mutex (never blocks producer).
    wakePipeWriteNonblocking(wfd);
}

pub fn pollEvent(event: [*c]abi.H2CO3LauncherEvent) c_int {
    const p = state.ensureInit() orelse return 0;
    _ = c.pthread_mutex_lock(&p.event_queue_mutex);
    defer _ = c.pthread_mutex_unlock(&p.event_queue_mutex);

    if (p.has_event_pipe == 0) return 0;

    var ret: c_int = 0;
    if (p.event_queue.head) |node| {
        p.event_queue.head = node.next;
        p.event_queue.count -= 1;
        if (p.event_queue.count <= 0 or node.next == null) {
            p.event_queue.tail = null;
            p.event_queue.count = 0;
        }
        if (event != null) event[0] = node.event;
        c.free(node);
        ret = 1;
    }

    // Drain residual wakeup bytes when the queue is empty so WaitForEvent(0) never spins.
    if (p.event_queue.count == 0) {
        p.event_queue.head = null;
        p.event_queue.tail = null;
        drainPipeLocked(p);
    }
    return ret;
}

fn nowMonotonicMs() i64 {
    var ts: c.struct_timespec = std.mem.zeroes(c.struct_timespec);
    if (c.clock_gettime(c.CLOCK_MONOTONIC, &ts) != 0) return 0;
    return @as(i64, @intCast(ts.tv_sec)) * 1000 + @divTrunc(@as(i64, @intCast(ts.tv_nsec)), 1_000_000);
}

pub fn waitForEvent(timeout_ms: c_int) c_int {
    const p = state.ensureInit() orelse return 0;
    _ = c.pthread_mutex_lock(&p.event_queue_mutex);
    if (p.has_event_pipe == 0) {
        _ = c.pthread_mutex_unlock(&p.event_queue_mutex);
        return 0;
    }
    if (p.event_queue.count > 0) {
        _ = c.pthread_mutex_unlock(&p.event_queue_mutex);
        return 1;
    }
    const epfd = p.epoll_fd;
    _ = c.pthread_mutex_unlock(&p.event_queue_mutex);

    if (epfd < 0) return 0;
    const deadline: i64 = if (timeout_ms > 0) nowMonotonicMs() + @as(i64, timeout_ms) else 0;

    while (true) {
        var remaining: c_int = timeout_ms;
        if (timeout_ms > 0) {
            const rem = deadline - nowMonotonicMs();
            if (rem <= 0) remaining = 0 else remaining = @intCast(@min(rem, @as(i64, std.math.maxInt(c_int))));
        }
        var ev: c.struct_epoll_event = std.mem.zeroes(c.struct_epoll_event);
        const n = c.epoll_wait(epfd, &ev, 1, remaining);
        if (n > 0) return 1;
        if (n == 0) return 0;
        // n < 0: retry on EINTR (with recomputed deadline), return 0 on other errors.
        if (c.__errno().* != c.EINTR) return 0;
        if (timeout_ms == 0) return 0;
        if (timeout_ms > 0 and nowMonotonicMs() >= deadline) return 0;
    }
}

pub fn getEventFd() c_int {
    const p = state.ensureInit() orelse return -1;
    _ = c.pthread_mutex_lock(&p.event_queue_mutex);
    defer _ = c.pthread_mutex_unlock(&p.event_queue_mutex);
    if (p.has_event_pipe == 0) return -1;
    return p.event_pipe_fd[0];
}

pub fn postEmptyEvent() void {
    const p = state.ensureInit() orelse return;
    _ = c.pthread_mutex_lock(&p.event_queue_mutex);
    const active = p.has_event_pipe != 0;
    const wfd = p.event_pipe_fd[1];
    _ = c.pthread_mutex_unlock(&p.event_queue_mutex);
    if (active) wakePipeWriteNonblocking(wfd);
}

pub fn hasEventPipe() bool {
    const p = state.ensureInit() orelse return false;
    _ = c.pthread_mutex_lock(&p.event_queue_mutex);
    defer _ = c.pthread_mutex_unlock(&p.event_queue_mutex);
    return p.has_event_pipe != 0;
}
