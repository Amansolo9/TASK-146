package com.eaglepoint.campus.domain.usecase;

import com.eaglepoint.campus.data.dao.UserDao;
import com.eaglepoint.campus.data.entity.UserEntity;
import com.eaglepoint.campus.domain.ErrorCodes;
import com.eaglepoint.campus.domain.Result;
import com.eaglepoint.campus.domain.security.PasswordHasher;
import com.eaglepoint.campus.domain.security.Session;

public class LoginUseCase {
    private final UserDao users;
    public LoginUseCase(UserDao users) { this.users = users; }

    public Result<UserEntity> run(String username, String password) {
        if (username == null || username.isEmpty() || password == null || password.isEmpty())
            return Result.err(ErrorCodes.VALIDATION, "username/password required");
        UserEntity u = users.findByUsername(username);
        if (u == null || !"ACTIVE".equals(u.status))
            return Result.err(ErrorCodes.AUTH_INVALID, "invalid credentials");
        if (!PasswordHasher.verify(password, u.passwordHash)) {
            users.setFailedLoginCount(u.id, u.failedLoginCount + 1);
            return Result.err(ErrorCodes.AUTH_INVALID, "invalid credentials");
        }
        users.setFailedLoginCount(u.id, 0);
        users.setLastLogin(u.id, System.currentTimeMillis());
        Session.set(u);
        return Result.ok(u, u.id);
    }

    public Result<Boolean> reauthenticateAdmin(String password) {
        UserEntity s = Session.current();
        if (s == null || !"ADMINISTRATOR".equals(s.role))
            return Result.err(ErrorCodes.ADMIN_ONLY, "administrator required");
        UserEntity fresh = users.findById(s.id);
        if (fresh == null || !PasswordHasher.verify(password, fresh.passwordHash))
            return Result.err(ErrorCodes.AUTH_INVALID, "invalid credentials");
        users.setLastSensitiveReauth(s.id, System.currentTimeMillis());
        Session.markReauth();
        return Result.ok(true);
    }
}
