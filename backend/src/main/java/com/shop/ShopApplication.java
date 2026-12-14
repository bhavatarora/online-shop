package com.shop;

import com.shop.shared.ShopProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.modulith.Modulithic;

/** The online shop. Modules are the packages below com.shop (LLD section 1). */
@SpringBootApplication
@Modulithic(sharedModules = "shared")
@EnableConfigurationProperties(ShopProperties.class)
public class ShopApplication {

  public static void main(String[] args) {
    SpringApplication.run(ShopApplication.class, args);
  }
}
