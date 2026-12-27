package com.shop.shared;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.util.Objects;
import java.util.UUID;
import javax.sql.DataSource;
import org.springframework.jdbc.datasource.DelegatingDataSource;

/**
 * Sets PostgreSQL's {@code app.tenant_id} whenever the application borrows a pooled connection and before each new
 * statement if the context changed meanwhile. It clears the setting before the connection goes back, so a pooled
 * connection never carries another tenant's rows into a later task.
 */
public final class TenantAwareDataSource extends DelegatingDataSource {

  public TenantAwareDataSource(DataSource target) {
    super(target);
  }

  @Override
  public Connection getConnection() throws SQLException {
    return tenantConnection(super.getConnection());
  }

  @Override
  public Connection getConnection(String username, String password) throws SQLException {
    return tenantConnection(super.getConnection(username, password));
  }

  private static Connection tenantConnection(Connection target) throws SQLException {
    UUID initial = TenantContext.current().map(TenantInfo::id).orElse(null);
    apply(target, initial);
    UUID[] applied = {initial};
    return (Connection) Proxy.newProxyInstance(
        Connection.class.getClassLoader(), new Class<?>[] {Connection.class}, (proxy, method, args) -> {
          if (method.getDeclaringClass() == Object.class) {
            return invoke(target, method, args);
          }
          String name = method.getName();
          if (name.equals("close") && (args == null || args.length == 0)) {
            try {
              if (!target.isClosed()) {
                apply(target, null);
                applied[0] = null;
              }
            } finally {
              target.close();
            }
            return null;
          }
          if (name.startsWith("prepare") || name.equals("createStatement")) {
            UUID wanted = TenantContext.current().map(TenantInfo::id).orElse(null);
            if (!Objects.equals(applied[0], wanted)) {
              apply(target, wanted);
              applied[0] = wanted;
            }
          }
          return invoke(target, method, args);
        });
  }

  private static Object invoke(Connection target, java.lang.reflect.Method method, Object[] args) throws Throwable {
    try {
      return method.invoke(target, args);
    } catch (InvocationTargetException e) {
      throw e.getCause();
    }
  }

  private static void apply(Connection connection, UUID tenantId) throws SQLException {
    try (PreparedStatement statement = connection.prepareStatement("select set_config('app.tenant_id', ?, false)")) {
      statement.setString(1, tenantId == null ? "" : tenantId.toString());
      statement.execute();
    }
  }
}
