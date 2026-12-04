import { buildModule } from "@nomicfoundation/hardhat-ignition/modules";

export default buildModule("LegatumRegulatedTokenModule", (module) => {
  const admin = module.getAccount(0);
  const token = module.contract("LegatumRegulatedToken", ["Legatum fictício", "LGT", admin]);
  return { token };
});
