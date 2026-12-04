import { network } from "hardhat";
import { parseUnits, stringToHex } from "viem";

const { viem } = await network.create();
const [admin, custody, recipient] = await viem.getWalletClients();
const token = await viem.deployContract("LegatumRegulatedToken", ["Legatum fictício", "LGT", admin.account.address]);
const BR = stringToHex("BR", { size: 2 });
const FR = stringToHex("FR", { size: 2 });
await token.write.configureWallet([custody.account.address, true, BR, 0n, parseUnits("1000000", 18)]);
await token.write.configureWallet([recipient.account.address, true, FR, 0n, parseUnits("1000000", 18)]);
await token.write.configureJurisdictionPair([BR, FR, true]);
await token.write.issue([custody.account.address, parseUnits("100000", 18)]);
const publicClient = await viem.getPublicClient();
process.stdout.write(JSON.stringify({ contract: token.address, custody: custody.account.address,
  recipient: recipient.account.address, deploymentBlock: (await publicClient.getBlockNumber()).toString() }) + "\n");
