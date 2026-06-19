package com.coldtrack.modules.identityaccess.application;

import com.coldtrack.modules.identityaccess.domain.UserAccount;

public interface TokenIssuer {

    String issue(UserAccount userAccount);
}
