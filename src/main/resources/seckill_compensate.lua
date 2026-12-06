-- Compensate only while the qualification still belongs to this user and DB was verified absent.
local voucherId=ARGV[1]
local userId=ARGV[2]
local orderId=ARGV[3]
local orderKey='seckill:order:'..voucherId
if redis.call('sismember',orderKey,userId)==1 then
  redis.call('srem',orderKey,userId)
  redis.call('incrby','seckill:stock:'..voucherId,1)
end
redis.call('hmset','seckill:event:'..orderId,'status','FAILED','lastError',ARGV[4])
redis.call('zrem','seckill:outbox:pending',orderId)
return 1
