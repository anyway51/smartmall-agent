from clients.base_client import BaseClient


class AgentClient(BaseClient):
    def evaluate_knowledge(
        self,
        token: str,
        query: str,
        strategy: str,
        limit: int = 3,
    ):
        return self.post(
            "/api/v1/agent/evaluations/knowledge-search",
            token=token,
            json={"query": query, "strategy": strategy, "limit": limit},
        )

    def evaluate_behavior(
        self,
        token: str,
        message: str,
        conversation_id: str,
    ):
        return self.post(
            "/api/v1/agent/evaluations/behavior-chat",
            token=token,
            json={"message": message, "conversationId": conversation_id},
        )

    def evaluation_configuration(self, token: str):
        return self.get(
            "/api/v1/agent/evaluations/configuration",
            token=token,
        )
