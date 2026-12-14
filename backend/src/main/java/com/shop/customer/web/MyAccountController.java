package com.shop.customer.web;

import com.shop.customer.IndianState;
import com.shop.customer.data.AddressEntity;
import com.shop.customer.domain.MyAccountService;
import com.shop.customer.domain.MyAccountService.AddressInput;
import com.shop.shared.CurrentUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** The logged-in customer's own details and addresses. */
@RestController
@RequestMapping("/api/v1")
@Tag(name = "My account")
class MyAccountController {

  private final MyAccountService myAccountService;

  MyAccountController(MyAccountService myAccountService) {
    this.myAccountService = myAccountService;
  }

  record Account(
      @Schema(types = {"string", "null"}) String name,
      @Schema(types = {"string", "null"}) String email,
      @Schema(types = {"string", "null"}) String phone) {}

  record AccountForm(String name, @Schema(types = {"string", "null"}) String phone) {}

  record Address(
      UUID id,
      String recipientName,
      String phone,
      String line1,
      @Schema(types = {"string", "null"}) String line2,
      @Schema(types = {"string", "null"}) String landmark,
      String city,
      IndianState state,
      String pinCode,
      boolean isDefault) {

    static Address of(AddressEntity a) {
      return new Address(a.id(), a.recipientName(), a.phone(), a.line1(), a.line2(), a.landmark(), a.city(), a.state(),
          a.pinCode(), a.isDefault());
    }
  }

  /** An address without its ID; isDefault = true makes it the default. */
  record AddressForm(
      String recipientName,
      String phone,
      String line1,
      @Schema(types = {"string", "null"}) String line2,
      @Schema(types = {"string", "null"}) String landmark,
      String city,
      IndianState state,
      String pinCode,
      @Schema(types = {"boolean", "null"}) Boolean isDefault) {

    AddressInput input() {
      return new AddressInput(recipientName, phone, line1, line2, landmark, city, state, pinCode, isDefault);
    }
  }

  @GetMapping("/account")
  @Operation(summary = "My name, email (from Google, read-only) and phone")
  public Account account() {
    var p = myAccountService.profile(CurrentUser.require().accountId());
    return new Account(p.name(), p.email(), p.phone());
  }

  @PutMapping("/account")
  @Operation(summary = "Change my name and phone")
  public Account changeAccount(@RequestBody AccountForm form) {
    var p = myAccountService.changeProfile(CurrentUser.require().accountId(), form.name(), form.phone());
    return new Account(p.name(), p.email(), p.phone());
  }

  @GetMapping("/addresses")
  @Operation(summary = "My addresses, the default first")
  public List<Address> addresses() {
    return myAccountService.addresses(CurrentUser.require().accountId()).stream().map(Address::of).toList();
  }

  @PostMapping("/addresses")
  @ResponseStatus(HttpStatus.CREATED)
  @Operation(summary = "Add an address (at most 10; the first becomes the default)")
  public Address addAddress(@RequestBody AddressForm form) {
    return Address.of(myAccountService.add(CurrentUser.require().accountId(), form.input()));
  }

  @PutMapping("/addresses/{id}")
  @Operation(summary = "Change one of my addresses")
  public Address changeAddress(@PathVariable UUID id, @RequestBody AddressForm form) {
    return Address.of(myAccountService.change(CurrentUser.require().accountId(), id, form.input()));
  }

  @DeleteMapping("/addresses/{id}")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  @Operation(summary = "Delete one of my addresses; if it was the default, the newest one becomes the default")
  public void deleteAddress(@PathVariable UUID id) {
    myAccountService.delete(CurrentUser.require().accountId(), id);
  }
}
