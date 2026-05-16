CREATE KEYSPACE IF NOT EXISTS eventticketingks
  WITH replication = {'class': 'SimpleStrategy', 'replication_factor': 1}
  AND durable_writes = true;