// Android owns routes and excludes this UID. The launcher passes the VPN fd by
// SCM_RIGHTS. Use one blocking worker in a dedicated process, without JNI globals.
#include "zeptun.h"
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <unistd.h>

static int number(const char *text, int min, int max) {
    if (!text || !*text) return -1;
    char *end;
    long n = strtol(text, &end, 10);
    return *end || n < min || n > max ? -1 : (int)n;
}

int main(int argc, char **argv) {
    if (argc != 3) return 2;
    int fd = number(getenv("AETHER_TUN_FD"), 3, 1048576);
    int mtu = number(argv[1], 1280, 1500);
    int port = number(argv[2], 1, 65535);
    if (fd < 0 || mtu < 0 || port < 0) return 2;

    ZeptunConfig cfg;
    if (zeptun_config_init(&cfg, ZEPTUN_PRESET_MOBILE)) return 3;
    cfg.device_kind = ZEPTUN_DEVICE_FD;
    cfg.tun_fd = fd;
    cfg.configure = cfg.auto_route = cfg.offload = 0;
    cfg.queues = cfg.workers = 1;
    cfg.mtu = mtu;
    cfg.io_backend = ZEPTUN_IO_EPOLL;
    cfg.stack_mode = ZEPTUN_STACK_USERSPACE;
    cfg.handler_kind = ZEPTUN_HANDLER_SOCKS5;
    cfg.socks5_udp = 1;
    cfg.socks5_pipeline = ZEPTUN_SOCKS5_PIPELINE_OFF;
    snprintf(cfg.socks5_server, sizeof cfg.socks5_server, "127.0.0.1:%d", port);
    // Receive credentials only on the private stdin pipe.
    char auth[514];
    if (!fgets(auth, sizeof auth, stdin) || !strchr(auth, '\n')) return 4;
    auth[strcspn(auth, "\n")] = 0;
    if (*auth) {
        char *pass = strchr(auth, ':');
        if (!pass || pass == auth || !pass[1]) return 4;
        *pass++ = 0;
        if (strlen(auth) >= sizeof cfg.socks5_username || strlen(pass) >= sizeof cfg.socks5_password) return 4;
        strcpy(cfg.socks5_username, auth);
        strcpy(cfg.socks5_password, pass);
    }
    Zeptun *tun = NULL;
    int rc = zeptun_create(&cfg, &tun);
    if (!rc) {
        fprintf(stderr, "Zeptun %s configured\n", zeptun_version_string());
        rc = zeptun_run(tun);
        zeptun_destroy(tun);
    }
    close(fd);
    if (rc) fprintf(stderr, "Zeptun error %d\n", rc);
    return rc ? 5 : 0;
}
