# Nginx 本地部署

保留原 [nginx.conf](nginx.conf)，Nginx 程序本体与日志已移到本地归档。管理端静态文件在 [frontend](../frontend)。

1. 在自己的 Nginx 安装目录中备份原 `conf/nginx.conf`，再使用本目录配置替换它；保留安装自带的 `conf/mime.types`。
2. 把 `frontend/` 的内容复制到 Nginx 安装目录的 `html/sky/`，使 `html/sky/index.html` 存在。
3. 从 Nginx 安装目录运行 `nginx -t`，通过后启动 Nginx。

配置监听本机 80 端口；`/api/` 转发到 `localhost:8080/admin/`，`/user/` 转发到后端用户接口，`/ws/` 为预留 WebSocket 转发。先启动后端，再访问 `http://localhost/`。

用户端与 WebSocket 是课程预留配置，当前源码尚未实现相应业务。
