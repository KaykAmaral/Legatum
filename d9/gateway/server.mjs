import http from "node:http";
import { readFileSync } from "node:fs";
import { timingSafeEqual } from "node:crypto";
import { createPublicClient, createWalletClient, http as rpcHttp, parseUnits, padHex } from "viem";
import { privateKeyToAccount } from "viem/accounts";

const required = ["D9_RPC_URL", "D9_PRIVATE_KEY", "D9_TOKEN_ADDRESS", "D9_CUSTODY_WALLET", "D9_API_TOKEN", "D9_CHAIN_ID", "D9_CURRENCY"];
for (const key of required) if (!process.env[key]) throw new Error(`${key} não configurado`);
const token = process.env.D9_API_TOKEN;
const address = process.env.D9_TOKEN_ADDRESS;
const custody = process.env.D9_CUSTODY_WALLET;
const chain = { id: Number(process.env.D9_CHAIN_ID), name: "D9 testnet", nativeCurrency: { name: "Ether", symbol: "ETH", decimals: 18 }, rpcUrls: { default: { http: [process.env.D9_RPC_URL] } } };
const account = privateKeyToAccount(process.env.D9_PRIVATE_KEY);
const publicClient = createPublicClient({ chain, transport: rpcHttp(process.env.D9_RPC_URL) });
const walletClient = createWalletClient({ account, chain, transport: rpcHttp(process.env.D9_RPC_URL) });
const artifact = JSON.parse(readFileSync(new URL("../artifacts/contracts/LegatumRegulatedToken.sol/LegatumRegulatedToken.json", import.meta.url)));
const abi = artifact.abi;
const deploymentBlock = BigInt(process.env.D9_DEPLOYMENT_BLOCK ?? "0");
const operationId = (value) => padHex(`0x${value.replaceAll("-", "")}`, { size: 32 });
const walletPattern = /^0x[a-fA-F0-9]{40}$/;
if (!walletPattern.test(address) || !walletPattern.test(custody) || !/^0x[a-fA-F0-9]{64}$/.test(process.env.D9_PRIVATE_KEY))
  throw new Error("Endereços ou chave D9 inválidos");
const uuidPattern = /^[a-f0-9]{8}-[a-f0-9]{4}-[1-8][a-f0-9]{3}-[89ab][a-f0-9]{3}-[a-f0-9]{12}$/i;
const country = (v) => `0x${Buffer.from(v, "ascii").toString("hex")}`;
const sameToken = (value) => {
  if (typeof value !== "string") return false;
  const a = Buffer.from(value), b = Buffer.from(`Bearer ${token}`);
  return a.length === b.length && timingSafeEqual(a, b);
};

function result(status, transactionReference = null, code = null, reason = null) {
  return { status, transactionReference, code, reason };
}
function reasonFor(error) {
  const message = String(error?.shortMessage ?? error?.message ?? "");
  if (message.includes("WalletNotApproved")) return ["WALLET_NOT_APPROVED", "Carteira não aprovada. Solicite a verificação da carteira."];
  if (message.includes("HoldingPeriodActive")) return ["HOLDING_PERIOD", "O prazo de carência ainda não terminou. Consulte a data de liberação."];
  if (message.includes("ConcentrationLimit")) return ["CONCENTRATION_LIMIT", "O limite de concentração da carteira seria excedido. Reduza o valor."];
  if (message.includes("JurisdictionBlocked")) return ["JURISDICTION_BLOCKED", "A transferência entre essas jurisdições está bloqueada. Solicite revisão."];
  if (message.includes("OperationAlreadyProcessed")) return ["ALREADY_PROCESSED", "A operação já foi processada. Consulte a referência anterior."];
  return null;
}
async function confirmedFromChain(id, input) {
  const expected = input.type === "PORTABILITY" ? "SuccessionSettled" : "RedemptionRecorded";
  for (const eventName of ["SuccessionSettled", "RedemptionRecorded"]) {
    const logs = await publicClient.getContractEvents({ address, abi, eventName, args: { operationId: id }, fromBlock: deploymentBlock });
    if (logs.length) {
      const args = logs[0].args;
      const amount = parseUnits(input.amount, 18);
      if (eventName !== expected || args.amount !== amount || args.from?.toLowerCase() !== custody.toLowerCase()
          || eventName === "SuccessionSettled" && args.to?.toLowerCase() !== input.recipientWallet?.toLowerCase())
        return result("BLOCKED", null, "OPERATION_MISMATCH", "A referência da rede não corresponde à operação autorizada.");
      const receipt = await publicClient.getTransactionReceipt({ hash: logs[0].transactionHash });
      if (receipt.status === "success" && receipt.to?.toLowerCase() === address.toLowerCase())
        return result("CONFIRMED", logs[0].transactionHash);
    }
  }
  return null;
}
async function handleOperation(input) {
  if (!uuidPattern.test(input.operationId) || !["PORTABILITY", "REDEMPTION"].includes(input.type)
      || typeof input.amount !== "string" || !/^\d+(\.\d{1,2})?$/.test(input.amount)
      || !/^[A-Z]{2}$/.test(input.structureCountry) || !/^[A-Z]{2}$/.test(input.beneficiaryCountry)
      || input.currency !== process.env.D9_CURRENCY || (input.type === "PORTABILITY" && !walletPattern.test(input.recipientWallet)))
    return result("BLOCKED", null, "INVALID_REQUEST", "Dados técnicos da operação inválidos.");
  const id = operationId(input.operationId);
  const prior = await confirmedFromChain(id, input);
  if (prior) return prior;
  const amount = parseUnits(input.amount, 18);
  if (amount <= 0n) return result("BLOCKED", null, "INVALID_REQUEST", "O valor deve ser maior que zero.");
  const functionName = input.type === "PORTABILITY" ? "settleSuccession" : "recordRedemption";
  const args = input.type === "PORTABILITY" ? [id, custody, input.recipientWallet, amount] : [id, custody, amount];
  if (input.type === "PORTABILITY") {
    const sourceApproved = await publicClient.readContract({ address, abi, functionName: "approved", args: [custody] });
    const targetApproved = await publicClient.readContract({ address, abi, functionName: "approved", args: [input.recipientWallet] });
    if (!sourceApproved || !targetApproved)
      return result("BLOCKED", null, "WALLET_NOT_APPROVED", "Carteira não aprovada. Solicite a verificação da carteira.");
    const sourceCountry = await publicClient.readContract({ address, abi, functionName: "jurisdiction", args: [custody] });
    const targetCountry = await publicClient.readContract({ address, abi, functionName: "jurisdiction", args: [input.recipientWallet] });
    if (sourceCountry !== country(input.structureCountry) || targetCountry !== country(input.beneficiaryCountry))
      return result("BLOCKED", null, "COUNTRY_MISMATCH", "A jurisdição da carteira difere da aprovada no processo.");
  }
  try {
    const { request } = await publicClient.simulateContract({ address, abi, functionName, args, account });
    const hash = await walletClient.writeContract(request);
    return result("PENDING", hash);
  } catch (error) {
    const blocked = reasonFor(error);
    if (!blocked) throw error;
    const [code, reason] = blocked;
    return result("BLOCKED", null, code, reason);
  }
}
async function status(input, hash) {
  if (!uuidPattern.test(input?.operationId)) return result("BLOCKED", null, "INVALID_REQUEST", "Identificador técnico inválido.");
  const confirmed = await confirmedFromChain(operationId(input.operationId), input);
  if (confirmed) return confirmed;
  if (!/^0x[a-fA-F0-9]{64}$/.test(hash ?? "")) return result("RECONCILIATION_REQUIRED");
  try {
    const receipt = await publicClient.getTransactionReceipt({ hash });
    if (receipt.status === "reverted") return result("BLOCKED", null, "ONCHAIN_REVERT", "A rede rejeitou a transação. Solicite revisão.");
  } catch { return result("PENDING", hash); }
  return result("RECONCILIATION_REQUIRED", hash);
}
const server = http.createServer(async (request, response) => {
  const send = (code, body) => { response.writeHead(code, { "Content-Type": "application/json", "Cache-Control": "no-store" }); response.end(JSON.stringify(body)); };
  if (!sameToken(request.headers.authorization)) return send(401, { error: "Não autorizado" });
  try {
    if (request.method === "POST" && request.url === "/operations") {
      let raw = "";
      for await (const chunk of request) { raw += chunk; if (raw.length > 4096) return send(413, { error: "Requisição muito grande" }); }
      return send(200, await handleOperation(JSON.parse(raw)));
    }
    if (request.method === "POST" && request.url === "/operations/reconcile") {
      let raw = "";
      for await (const chunk of request) { raw += chunk; if (raw.length > 4096) return send(413, { error: "Requisição muito grande" }); }
      const body = JSON.parse(raw);
      return send(200, await status(body.transfer, body.transactionReference));
    }
    return send(404, { error: "Rota desconhecida" });
  } catch { return send(503, { error: "A reconciliação está temporariamente indisponível" }); }
});
const actualChain = await publicClient.getChainId();
if (actualChain !== chain.id) throw new Error("D9_CHAIN_ID não corresponde ao RPC configurado");
server.listen(Number(process.env.PORT ?? process.env.D9_PORT ?? "8787"), process.env.D9_HOST ?? "127.0.0.1");
