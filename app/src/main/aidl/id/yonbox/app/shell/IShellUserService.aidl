package id.yonbox.app.shell;

interface IShellUserService {
    void destroy() = 16777114;
    String exec(String command) = 1;
    int getUid() = 2;
}
