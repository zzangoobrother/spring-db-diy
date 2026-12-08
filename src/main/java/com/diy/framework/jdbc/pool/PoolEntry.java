package com.diy.framework.jdbc.pool;

import java.sql.Connection;

record PoolEntry(Connection physical, ConnectionState defaults) {
}
