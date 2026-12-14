package com.shop.customer.domain;

import com.shop.customer.IndianState;
import com.shop.customer.data.AccountEntity;
import com.shop.customer.data.AccountRepository;
import com.shop.customer.data.AddressEntity;
import com.shop.customer.data.AddressRepository;
import com.shop.shared.ApiError.FieldError;
import com.shop.shared.ApiException;
import com.shop.shared.Ids;
import com.shop.shared.IndianFormats;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * A customer's own account and addresses. The account ID always comes from the session; every query has it, so
 * another customer's address is not found (404).
 */
@Service
public class MyAccountService {

  public static final int MAX_ADDRESSES = 10;

  public record Profile(String name, String email, String phone) {}

  public record AddressInput(
      String recipientName, String phone, String line1, String line2, String landmark, String city, IndianState state,
      String pinCode, Boolean isDefault) {}

  private final AccountRepository accountRepository;
  private final AddressRepository addressRepository;
  private final Clock clock;

  MyAccountService(AccountRepository accountRepository, AddressRepository addressRepository, Clock clock) {
    this.accountRepository = accountRepository;
    this.addressRepository = addressRepository;
    this.clock = clock;
  }

  @Transactional(readOnly = true)
  public Profile profile(UUID me) {
    AccountEntity a = accountRepository.findById(me).orElseThrow(ApiException::notFound);
    return new Profile(a.name(), a.contactEmail(), a.phone());
  }

  /** The name and phone can be edited; the email comes from Google. */
  @Transactional
  public Profile changeProfile(UUID me, String name, String phone) {
    List<FieldError> errors = new ArrayList<>();
    String cleanName = text(name);
    if (cleanName == null) {
      errors.add(new FieldError("name", "Enter your name"));
    } else if (cleanName.length() > 100) {
      errors.add(new FieldError("name", "At most 100 characters"));
    }
    String cleanPhone = null;
    if (text(phone) != null) {
      cleanPhone = IndianFormats.mobile(phone).orElse(null);
      if (cleanPhone == null) {
        errors.add(new FieldError("phone", "Enter a 10-digit Indian mobile number"));
      }
    }
    if (!errors.isEmpty()) {
      throw ApiException.validation(errors);
    }
    AccountEntity a = accountRepository.findById(me).orElseThrow(ApiException::notFound);
    a.changeProfile(cleanName, cleanPhone, clock.instant());
    return new Profile(a.name(), a.contactEmail(), a.phone());
  }

  @Transactional(readOnly = true)
  public List<AddressEntity> addresses(UUID me) {
    return addressRepository.listOf(me);
  }

  /** At most 10 addresses; the first becomes the default. */
  @Transactional
  public AddressEntity add(UUID me, AddressInput input) {
    Instant now = clock.instant();
    accountRepository.lock(me).orElseThrow(ApiException::notFound);
    long count = addressRepository.countByAccountId(me);
    if (count >= MAX_ADDRESSES) {
      throw ApiException.validation(List.of(new FieldError("address", "You can keep at most 10 addresses")));
    }
    AddressEntity address = new AddressEntity(Ids.newId(), me, now);
    fill(address, input, now);
    boolean makeDefault = count == 0 || Boolean.TRUE.equals(input.isDefault());
    if (makeDefault) {
      addressRepository.clearDefault(me);
    }
    address.markDefault(makeDefault, now);
    return addressRepository.saveAndFlush(address);
  }

  /** Changes an address; isDefault = true makes it the default. The default cannot be switched off directly. */
  @Transactional
  public AddressEntity change(UUID me, UUID id, AddressInput input) {
    Instant now = clock.instant();
    accountRepository.lock(me).orElseThrow(ApiException::notFound);
    AddressEntity address = addressRepository.findOwn(id, me).orElseThrow(ApiException::notFound);
    fill(address, input, now);
    if (Boolean.TRUE.equals(input.isDefault()) && !address.isDefault()) {
      addressRepository.saveAndFlush(address);
      addressRepository.clearDefault(me);
      address = addressRepository.findOwn(id, me).orElseThrow();
      address.markDefault(true, now);
    }
    return addressRepository.saveAndFlush(address);
  }

  /** Deleting the default makes the newest remaining address the default. */
  @Transactional
  public void delete(UUID me, UUID id) {
    Instant now = clock.instant();
    accountRepository.lock(me).orElseThrow(ApiException::notFound);
    AddressEntity address = addressRepository.findOwn(id, me).orElseThrow(ApiException::notFound);
    boolean wasDefault = address.isDefault();
    addressRepository.delete(address);
    addressRepository.flush();
    if (wasDefault) {
      addressRepository.listOf(me).stream().findFirst().ifPresent(newest -> newest.markDefault(true, now));
    }
  }

  private static void fill(AddressEntity address, AddressInput in, Instant now) {
    List<FieldError> errors = new ArrayList<>();
    String name = required(in.recipientName(), "recipientName", 100, "Enter the name of the person receiving the parcel", errors);
    String phone = IndianFormats.mobile(in.phone()).orElse(null);
    if (phone == null) {
      errors.add(new FieldError("phone", "Enter a 10-digit Indian mobile number"));
    }
    String line1 = required(in.line1(), "line1", 150, "Enter the house number and street", errors);
    String line2 = optional(in.line2(), "line2", 150, errors);
    String landmark = optional(in.landmark(), "landmark", 100, errors);
    String city = required(in.city(), "city", 80, "Enter the city or town", errors);
    if (in.state() == null) {
      errors.add(new FieldError("state", "Choose the state"));
    }
    String pin = text(in.pinCode());
    if (!IndianFormats.isPinCode(pin)) {
      errors.add(new FieldError("pinCode", "Enter a 6-digit PIN code that does not start with 0"));
    }
    if (!errors.isEmpty()) {
      throw ApiException.validation(errors);
    }
    address.change(name, phone, line1, line2, landmark, city, in.state(), pin, now);
  }

  private static String text(String value) {
    if (value == null) {
      return null;
    }
    String t = value.trim();
    return t.isEmpty() ? null : t;
  }

  private static String required(String value, String field, int max, String missing, List<FieldError> errors) {
    String t = text(value);
    if (t == null) {
      errors.add(new FieldError(field, missing));
    } else if (t.length() > max) {
      errors.add(new FieldError(field, "At most " + max + " characters"));
    }
    return t;
  }

  private static String optional(String value, String field, int max, List<FieldError> errors) {
    String t = text(value);
    if (t != null && t.length() > max) {
      errors.add(new FieldError(field, "At most " + max + " characters"));
    }
    return t;
  }
}
