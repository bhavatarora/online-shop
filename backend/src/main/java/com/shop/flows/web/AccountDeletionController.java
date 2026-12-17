package com.shop.flows.web;

import com.shop.flows.AccountDeletion;
import com.shop.shared.CurrentUser;
import com.shop.shared.LoggedInUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/account")
@Tag(name = "My account")
class AccountDeletionController {

  private final AccountDeletion accountDeletion;
  private final CurrentUser currentUser;

  AccountDeletionController(AccountDeletion accountDeletion, CurrentUser currentUser) {
    this.accountDeletion = accountDeletion;
    this.currentUser = currentUser;
  }

  @DeleteMapping
  @ResponseStatus(HttpStatus.NO_CONTENT)
  @Operation(summary = "Delete my account; needs a recent login; refused while an order, return or refund is open")
  public void delete() {
    LoggedInUser user = currentUser.requireRecentLogin();
    accountDeletion.delete(user.accountId(), user.admin());
  }
}
