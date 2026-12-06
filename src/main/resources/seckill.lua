local voucherId=ARGV[1]
local userId=ARGV[2]
local orderId=ARGV[3]
local now=tonumber(ARGV[4])
local stockKey='seckill:stock:'..voucherId
local orderKey='seckill:order:'..voucherId
local begin=tonumber(redis.call('get','seckill:begin:'..voucherId) or '0')
local finish=tonumber(redis.call('get','seckill:end:'..voucherId) or '0')
if begin>0 and now<begin then return 3 end
if finish>0 and now>finish then return 4 end
local stock=tonumber(redis.call('get',stockKey) or '-1')
if stock<=0 then return 1 end
if redis.call('sismember',orderKey,userId)==1 then return 2 end
redis.call('incrby',stockKey,-1)
redis.call('sadd',orderKey,userId)
redis.call('hmset','seckill:event:'..orderId,'orderId',orderId,'userId',userId,'voucherId',voucherId,'status','PENDING','attempts','0')
redis.call('zadd','seckill:outbox:pending',now,orderId)
redis.call('expire','seckill:event:'..orderId,604800)
return 0
