// Receive a single VpnService descriptor before replacing this process with Aether.
// ProcessBuilder closes inherited descriptors, so use a per-launch local socket.
#define _GNU_SOURCE
#include <sys/socket.h>
#include <sys/un.h>
#include <stddef.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <unistd.h>

int main(int argc, char **argv) {
    if (argc < 3) return 2;
    alarm(12);
    struct sockaddr_un addr = {.sun_family = AF_UNIX};
    size_t n = strlen(argv[1]);
    if (n == 0 || n >= sizeof(addr.sun_path)) return 2;
    memcpy(addr.sun_path + 1, argv[1], n);
    int server = socket(AF_UNIX, SOCK_STREAM | SOCK_CLOEXEC, 0);
    if (server < 0 || bind(server, (struct sockaddr *)&addr,
            offsetof(struct sockaddr_un, sun_path) + 1 + n) || listen(server, 1)) {
        perror("TUN listener");
        return 3;
    }
    int peer = accept(server, NULL, NULL);
    close(server);
    struct ucred cred;
    socklen_t len = sizeof(cred);
    if (peer < 0 || getsockopt(peer, SOL_SOCKET, SO_PEERCRED, &cred, &len) ||
        cred.uid != getuid() || cred.pid != getppid()) return 4;

    char marker;
    struct iovec vec = {&marker, 1};
    union { struct cmsghdr align; char data[CMSG_SPACE(sizeof(int))]; } buf;
    struct msghdr msg = {.msg_iov = &vec, .msg_iovlen = 1,
                         .msg_control = buf.data, .msg_controllen = sizeof(buf.data)};
    if (recvmsg(peer, &msg, 0) != 1 || (msg.msg_flags & MSG_CTRUNC)) return 5;
    close(peer);
    struct cmsghdr *c = CMSG_FIRSTHDR(&msg);
    if (!c || c->cmsg_level != SOL_SOCKET || c->cmsg_type != SCM_RIGHTS ||
        c->cmsg_len != CMSG_LEN(sizeof(int))) return 6;
    int fd;
    memcpy(&fd, CMSG_DATA(c), sizeof(fd));
    char value[24];
    snprintf(value, sizeof(value), "%d", fd);
    if (setenv("AETHER_TUN_FD", value, 1)) return 7;
    alarm(0);
    execv(argv[2], &argv[2]);
    perror("exec Aether");
    return 8;
}
